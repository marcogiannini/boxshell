#!/usr/bin/env python3
"""Finto gestionale di magazzino via Telnet, per provare la vista guidata.

Sulla porta 2424 le scelte vanno confermate con Invio, sulla 2425 basta il tasto.
Scrive in /tmp/gestionale-<porta>.log ogni dato ricevuto.
"""
import select
import socketserver
import threading

MENU = ("MAGAZZINO DI PROVA", "", "1 MAGAZZINO", "2 SPEDIZIONE", "4 SPED DIRETTA", "5 ACCETTAZIONE", "6 INVENTARIO",
        "7 UTILITY", "8 CAMBIO OPERATORE", "", "SCELTA:")


class Sessione(socketserver.StreamRequestHandler):
    rbufsize = 0  # così select vede davvero se è arrivato altro

    def schermo(self, *righe):
        self.wfile.write(("\x1b[2J\x1b[H" + "\r\n".join(righe)).encode())

    def tasto(self):
        while True:
            c = self.rfile.read(1)
            if not c:
                raise EOFError
            if c == b"\xff":
                v = self.rfile.read(2)
                if v[0] == 250:
                    while self.rfile.read(1) != b"\xf0":
                        pass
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
                continue
            if c == "\x7f":
                if t:
                    t = t[:-1]
                    self.wfile.write(b"\b \b")
                continue
            self.wfile.write(c.encode("latin-1"))
            t += c
            if subito:
                return t

    def registra(self, s):
        with open("/tmp/gestionale-%d.log" % self.server.server_address[1], "a") as f:
            f.write(s + "\n")

    def handle(self):
        self.wfile.write(bytes([255, 251, 1, 255, 251, 3]))
        subito = self.server.server_address[1] == 2425
        try:
            while True:
                self.schermo(*MENU)
                s = self.campo(subito)
                self.registra("SCELTA " + s)
                if s == "7":
                    while True:
                        self.schermo("UTILITY", "", "1 STAMPA ETICHETTE", "2 RISTAMPA", "", "SCELTA:")
                        if self.campo(subito) == "0":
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
        except (EOFError, OSError, IndexError):
            pass


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


for porta in (2424, 2425):
    open("/tmp/gestionale-%d.log" % porta, "w").close()
    s = Server(("127.0.0.1", porta), Sessione)
    threading.Thread(target=s.serve_forever).start()
