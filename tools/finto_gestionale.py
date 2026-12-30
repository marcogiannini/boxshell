#!/usr/bin/env python3
"""Finto gestionale di magazzino via Telnet, per provare la vista guidata.

Sulla porta 2424 le scelte vanno confermate con Invio, sulla 2425 basta il tasto.
Sulla 2426 il server non fa l'eco e da un sottomenu si esce con Esc.
Le porte 2434 e 2435 servono alle schermate dello store: testi più veri, in italiano e in inglese.
Scrive in /tmp/gestionale-<porta>.log ogni dato ricevuto.
"""
import struct
import socket
import os
import select
import socketserver
import threading
import time

MENU = ("MAGAZZINO DI PROVA", "", "1 MAGAZZINO", "2 SPEDIZIONE", "4 SPED DIRETTA", "5 ACCETTAZIONE", "6 INVENTARIO",
        "7 UTILITY", "8 CAMBIO OPERATORE", "", "SCELTA:")


INGLESE = {
    "MAGAZZINO DI PROVA": "MAIN WAREHOUSE", "1 MAGAZZINO": "1 WAREHOUSE", "2 SPEDIZIONE": "2 SHIPPING", "4 SPED DIRETTA": "4 DIRECT SHIPPING",
    "5 ACCETTAZIONE": "5 RECEIVING", "6 INVENTARIO": "6 INVENTORY", "7 UTILITY": "7 UTILITIES", "8 CAMBIO OPERATORE": "8 CHANGE USER",
    "SCELTA:": "CHOICE:", "INVENTARIO": "INVENTORY", "UBICAZIONE: A-03-12": "LOCATION: A-03-12", "ARTICOLO: VT-0540": "ITEM: VT-0540",
    "DESCRIZIONE: VITE TE 5X40 ZINCATA": "DESCRIPTION: HEX SCREW 5X40 ZINC", "GIACENZA: 1250": "STOCK: 1250",
    "F3=ESCI  F5=CONFERMA": "F3=EXIT  F5=CONFIRM", "QUANTITA CONTATA:": "COUNTED QUANTITY:",
}


class Sessione(socketserver.StreamRequestHandler):
    rbufsize = 0  # così select vede davvero se è arrivato altro

    def schermo(self, *righe):
        porta = self.server.server_address[1]
        if porta == 2434:
            righe = [r.replace(" DI PROVA", " CENTRALE") for r in righe]
        if porta == 2435:
            righe = [INGLESE.get(r, r) for r in righe]
        self.wfile.write(("\x1b[2J\x1b[H" + "\r\n".join(righe)).encode())

    def tasto(self):
        while True:
            while not select.select([self.request], [], [], 0.2)[0]:
                if os.path.exists("/tmp/gestionale-cade") and os.path.getmtime("/tmp/gestionale-cade") > self.inizio:
                    # Come una linea che cade: chiusura secca, senza saluti.
                    self.request.setsockopt(socket.SOL_SOCKET, socket.SO_LINGER, struct.pack("ii", 1, 0))
                    raise EOFError
            c = self.rfile.read(1)
            if not c:
                raise EOFError
            if c == b"\xff":
                v = self.rfile.read(2)
                if v[0] == 250:
                    while self.rfile.read(1) != b"\xf0":
                        pass
                self.registra("COMANDO %r" % v)
                continue
            if c != b"\0":
                return c.decode("latin-1")

    def campo(self, subito=False):
        t = ""
        while True:
            c = self.tasto()
            self.registra(repr(c))
            if c == "\r":
                return t
            if c == "\x1b":
                seq = c
                if select.select([self.request], [], [], 0.2)[0]:  # i tasti funzione sono tre caratteri
                    seq += self.tasto() + self.tasto()
                self.registra(repr(seq))
                if seq == "\x1bOR":
                    return "F3"
                if seq == "\x1b" and self.muto():
                    return "ESC"
                continue
            if c == "\x7f":
                if t:
                    t = t[:-1]
                    self.wfile.write(b"\b \b")
                continue
            if c == "\n":
                continue  # l'Invio può arrivare come CR LF
            if not self.muto():
                self.wfile.write(c.encode("latin-1"))
            t += c
            if subito:
                return t

    def muto(self):
        return self.server.server_address[1] == 2426

    def registra(self, s):
        with open("/tmp/gestionale-%d.log" % self.server.server_address[1], "a") as f:
            f.write(time.strftime("%M:%S ") + s + "\n")

    def handle(self):
        self.inizio = time.time()
        self.registra("ENTRA")
        # Il server muto chiede solo il tipo di terminale e non offre l'eco.
        self.wfile.write(bytes([255, 253, 24] if self.muto() else [255, 251, 1, 255, 251, 3]))
        subito = self.server.server_address[1] == 2425
        try:
            while True:
                self.schermo(*MENU)
                s = self.campo(subito)
                self.registra("SCELTA " + s)
                if s == "1":
                    self.schermo("MAGAZZINO", "", "1 SPOSTA ARTICOLO", "2 CAMBIO UBICAZIONE", "3 CAMBIO DEPOSITO", "4 RICERCA ARTICOLO",
                                 "5 VISUALIZZA UBICAZIONE", "6 VISUALIZZA CONTENITORE", "", "SCELTA:")
                    self.campo()
                if s == "7":
                    while True:
                        self.schermo("UTILITY", "", "1 STAMPA ETICHETTE", "2 RISTAMPA", "", "SCELTA:")
                        if self.campo(subito) == ("ESC" if self.muto() else "0"):
                            break
                if s == "6":
                    self.schermo("INVENTARIO", "", "UBICAZIONE: A-03-12", "ARTICOLO: VT-0540", "DESCRIZIONE: VITE TE 5X40 ZINCATA",
                                 "GIACENZA: 1250", "", "F3=ESCI  F5=CONFERMA", "", "QUANTITA CONTATA:")
                    q = self.campo()
                    if q == "F3":
                        continue
                    self.registra("QUANTITA " + q)
                    self.schermo("INVENTARIO", "", "ERRORE: CODICE NON TROVATO", "", "ARTICOLO:")
                    self.registra("ARTICOLO " + self.campo())
        except (EOFError, OSError, IndexError) as e:
            self.registra("ESCE %r" % e)


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True

    def shutdown_request(self, request):
        self.close_request(request)


for porta in (2424, 2425, 2426, 2434, 2435):
    open("/tmp/gestionale-%d.log" % porta, "w").close()
    s = Server(("127.0.0.1", porta), Sessione)
    threading.Thread(target=s.serve_forever).start()
