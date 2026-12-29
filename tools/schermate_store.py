#!/usr/bin/env python3
"""Schermate della scheda del Play Store, in italiano e in inglese: telefono 1080x1920 e tablet 2560x1440."""
import base64
import glob
import json
import os
import zlib

novita = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "prova_novita.py")).read()
qui = os.path.dirname(os.path.abspath(__file__))
exec(novita[:novita.index("def lista():")].replace("os.path.abspath(__file__)", "os.path.join(qui, 'x')"))  # stesse funzioni di comando
exec(novita[novita.index("def esatto("):novita.index("def menu(")])

LINGUE = {
    "it": dict(cerca="Cerca o scrivi", altro="Altre azioni", accetta="Accetta e collegati", password="Password di", collegati="Collegati", imposta="Impostazioni", qr="Mostra QR",
               comandi="Comandi", aggiungi="Aggiungi comando", nome="Nome (facoltativo)", comando="Comando", salva="Salva", file="File del server", due="Affianca due", menu="Cambio operatore",
               inventario="Inventario", giacenza="Giacenza", importa="Aggiungi", locale="it-IT", porta=2434,
               host=("Server web", "NAS di casa", "Router", "Magazzino"), gruppi=("Casa", "Lavoro"),
               voci=(("Riavvia un servizio", "sudo systemctl restart {servizio}"), ("Spazio su disco", "df -h"), ("Aggiorna il sistema", "sudo apt update && sudo apt upgrade"), ("Registro", "journalctl -n 50 -u {servizio}"))),
    "en": dict(cerca="Search or type", altro="More actions", accetta="Accept and connect", password="Password for", collegati="Connect", imposta="Settings", qr="Show QR",
               comandi="Commands", aggiungi="Add snippet", nome="Name (optional)", comando="Command", salva="Save", file="Server files", due="Two sessions", menu="Change user",
               inventario="Inventory", giacenza="Stock", importa="Add", locale="en-US", porta=2435,
               host=("Web server", "Home NAS", "Router", "Warehouse"), gruppi=("Home", "Work"),
               voci=(("Restart a service", "sudo systemctl restart {service}"), ("Disk space", "df -h"), ("Update the system", "sudo apt update && sudo apt upgrade"), ("Service log", "journalctl -n 50 -u {service}"))),
}


def lista():
    for _ in range(5):
        sh("shell", "am", "start", "-n", P + "/.ui.MainActivity", "--activity-clear-top", "--activity-single-top")
        for _ in range(5):
            time.sleep(1.5)
            if any(L["cerca"] in t for t in testi()):
                return
        tasto(4)


def menu(voce):
    tocca(L["altro"]); time.sleep(1)
    for _ in range(4):
        if any(voce.lower() in t.lower() for t in testi()):
            break
        a, b, c, d = [limiti(x) for x in nodi() if x.get("class") == "android.widget.ListView"][-1]
        sh("shell", "input", "swipe", str((a + c) // 2), str(int(b + (d - b) * 0.8)), str((a + c) // 2), str(int(b + (d - b) * 0.2)), "400"); time.sleep(1)
    tocca(voce); time.sleep(1)


def importa():
    web, nas, router, mag = L["host"]; casa, lavoro = L["gruppi"]
    h = [dict(id="web", protocol="SSH", name=web, user="marco", host="10.0.2.2", group=lavoro), dict(id="mag", protocol="TELNET", name=mag, host="10.0.2.2", port=L["porta"], group=lavoro),
         dict(id="nas", protocol="SSH", name=nas, user="admin", host="192.168.1.20", group=casa), dict(id="rou", protocol="MOSH", name=router, user="root", host="192.168.1.1", group=casa)]
    z = zlib.compressobj(9, zlib.DEFLATED, -15)
    link = "boxshell://config?d=" + base64.urlsafe_b64encode(z.compress(json.dumps({"v": 1, "s": {}, "h": h}).encode()) + z.flush()).decode().rstrip("=")
    sh("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", "'%s'" % link)
    trova("10.0.2.2"); tocca(L["importa"], ultimo=True); time.sleep(1)


def server_web():
    lista(); esatto(L["host"][0]); time.sleep(4)
    if any(L["accetta"] in t for t in testi()):
        tocca(L["accetta"])
    if any(L["password"] in t for t in testi()) or trova(L["password"]):
        scrivi("prova"); tocca(L["collegati"], ultimo=True); time.sleep(5)


def sotto(etichetta, testo):
    """Come campo(), ma l'etichetta deve essere proprio quella: «Comando» sta anche in «Aggiungi comando»."""
    a, b, c, d = limiti([n for n in nodi() if n.get("text") == etichetta][-1])
    sh("shell", "input", "tap", str(a + int(60 * DENS)), str(d + int(28 * DENS))); time.sleep(1); scrivi(testo); time.sleep(0.5)


def riga(t):
    scrivi(t); tasto(66); time.sleep(2)


def barra():
    for c in ("enter", "clock -e hhmm 1000", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4 -e fully true", "network -e mobile show -e datatype none -e level 4 -e fully true", "notifications -e visible false"):
        sh("shell", "am broadcast -a com.android.systemui.demo -e command " + c)


def prepara(misura, densita):
    global DENS
    sh("shell", "am", "force-stop", P); sh("shell", "pm", "clear", P)
    sh("shell", "wm", "size", misura); sh("shell", "wm", "density", str(densita)); time.sleep(5); DENS = densita / 160
    sh("shell", "pm", "grant", P, "android.permission.POST_NOTIFICATIONS")
    sh("shell", "cmd", "locale", "set-app-locales", P, "--locales", L["locale"])
    barra()
    sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity"); time.sleep(3)
    importa()


def scatta(nome):
    global numero
    numero = N[nome] - 1
    time.sleep(1.5); foto("%s-%s" % (lingua, nome))


N = {n: i + 1 for i, n in enumerate(("home", "menu", "terminale", "giacenza", "file", "comandi", "qr", "tablet-affiancate", "tablet-home", "tablet-menu"))}


def telefono():
    prepara("1080x1920", 400)
    lista(); esatto(L["host"][3]); trova(L["menu"]); chiudi_tastiera(); scatta("menu")
    tocca(L["inventario"]); trova(L["giacenza"]); time.sleep(1); scrivi("1248"); scatta("giacenza")
    lista(); server_web(); riga("clear; ls -l; echo; df -h /; echo; uptime"); chiudi_tastiera(); scatta("terminale")
    menu(L["file"]); trova("docker-compose"); scatta("file"); lista(); scatta("home")
    tocca(L["comandi"])
    for n, c in L["voci"]:
        tocca(L["aggiungi"]); campo(L["nome"], n); sotto(L["comando"], c); chiudi_tastiera(); tocca(L["salva"], ultimo=True)
    chiudi_tastiera(); scatta("comandi")
    lista(); tocca(L["imposta"]); cerca(L["qr"]); tocca(L["qr"]); time.sleep(1); tocca(L["qr"], ultimo=True); time.sleep(2); scatta("qr")


def tablet():
    prepara("2560x1440", 320)
    lista(); esatto(L["host"][3]); trova(L["menu"]); chiudi_tastiera(); scatta("tablet-menu")
    server_web(); riga("clear; ls -l; echo; df -h /; echo; uptime"); chiudi_tastiera()
    menu(L["due"]); chiudi_tastiera(); scatta("tablet-affiancate")
    sh("shell", "wm", "density", "270"); time.sleep(5); barra(); lista(); time.sleep(2); scatta("tablet-home")


os.makedirs("schermate", exist_ok=True)
sh("install", "-r", "app/build/outputs/apk/play/release/app-play-release.apk", check=True)
sh("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
errori = []
for lingua, L in LINGUE.items():
    for f in (telefono, tablet):
        try:
            f(); ok("%s %s" % (lingua, f.__name__))
        except (SystemExit, Exception) as e:
            numero = 90 + len(errori); foto("errore"); errori.append(1); print("ERRORE  [%s %s] %r" % (lingua, f.__name__, e), flush=True)

from PIL import Image
for f in sorted(glob.glob("schermate/*.png")):
    Image.open(f).convert("RGB").save(f, optimize=True)
    t = base64.b64encode(open(f, "rb").read()).decode()
    for i in range(0, len(t), 8000):
        print("MINI %s %s" % (os.path.basename(f), t[i:i + 8000]))
raise SystemExit(len(errori))
