#!/usr/bin/env python3
"""Schermate in italiano per la scheda del Play Store e video del servizio in primo piano."""
import base64
import glob
import io
import os
import subprocess
import time

src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "prova_emulatore.py")).read()
exec(src[:src.index("def prova():")])  # stesse funzioni di comando dell'emulatore

os.makedirs("schermate", exist_ok=True)
sh("install", "-r", "app/build/outputs/apk/play/release/app-play-release.apk", check=True)
sh("shell", "pm", "grant", P, "android.permission.POST_NOTIFICATIONS")
sh("shell", "cmd", "locale", "set-app-locales", P, "--locales", "it-IT")
sh("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
for c in ("enter", "clock -e hhmm 1000", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4", "notifications -e visible false"):
    sh("shell", "am broadcast -a com.android.systemui.demo -e command " + c)


def vista(url):
    sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity")
    sh("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", url)
    tocca("Collegati a")


def salva(host, utente, nome):
    tocca("Aggiungi host"); scrivi(host); tocca("Utente"); scrivi(utente); sh("shell", "input", "keyevent", "4"); time.sleep(1)
    tocca("Nome (facoltativo)"); scrivi(nome); sh("shell", "input", "keyevent", "4"); time.sleep(1); tocca("Salva"); time.sleep(1)


sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity")
trova("Aggiungi host")
video = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "100", "--bit-rate", "3000000", "/sdcard/servizio.mp4"])
vista("ssh://prova@10.0.2.2"); tocca("Accetta e collegati"); trova("Password di"); scrivi("prova"); tocca("Collegati", ultimo=True); time.sleep(4)
scrivi("clear; for i in $(seq 60); do echo lavoro in corso $i; sleep 1; done"); sh("shell", "input", "keyevent", "66"); time.sleep(5)
sh("shell", "input", "keyevent", "3"); time.sleep(3)
sh("shell", "cmd", "statusbar", "expand-notifications"); time.sleep(5)
tocca("sessione SSH"); time.sleep(5)
sh("shell", "input", "keyevent", "3"); time.sleep(2)
sh("shell", "cmd", "statusbar", "expand-notifications"); time.sleep(4)
if not any("Chiudi tutte" in t for t in testi()):
    n = trova("sessione SSH"); a, b, c, d = map(int, re.findall(r"\d+", n["bounds"]))
    sh("shell", "input", "swipe", str((a + c) // 2), str(b), str((a + c) // 2), str(b + 500), "400"); time.sleep(2)
tocca("Chiudi tutte"); time.sleep(5)
sh("shell", "pkill", "-INT", "screenrecord"); video.wait(); time.sleep(2)
sh("pull", "/sdcard/servizio.mp4", "schermate/servizio-in-primo-piano.mp4")
sh("shell", "cmd", "statusbar", "collapse")

sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity"); time.sleep(2)
salva("server.example.com", "marco", "Server web"); salva("192.168.1.20", "admin", "NAS di casa"); salva("192.168.1.1", "root", "Router")
foto("host")
vista("telnet://10.0.2.2:2424"); trova("Cambio operatore"); time.sleep(1); foto("menu-guidato")
tocca("Inventario"); trova("Giacenza"); time.sleep(1); scrivi("1248"); time.sleep(1); foto("dati-guidati")
vista("ssh://prova@10.0.2.2"); trova("Password di"); scrivi("prova"); tocca("Collegati", ultimo=True); time.sleep(4)
scrivi("cd /usr; clear; PS1='marco@server:~$ '"); sh("shell", "input", "keyevent", "66"); time.sleep(1)
scrivi("ls --color=always -l; df -h /"); sh("shell", "input", "keyevent", "66"); time.sleep(3)
sh("shell", "input", "keyevent", "4"); time.sleep(2); foto("terminale")
for _ in range(3):  # torna all'elenco degli host, qualunque schermata ci sia sotto
    if any("Impostazioni" in t for t in testi()):
        break
    tocca("Indietro")
tocca("Impostazioni"); time.sleep(2); foto("impostazioni")
for _ in range(6):
    sh("shell", "input", "swipe", "500", "1700", "500", "500", "200"); time.sleep(1)
trova("Informativa sulla privacy")
assert not any("Ko-fi" in t for t in testi()), "Il link per le donazioni è ancora nella versione Play"
ok("versione Play senza donazioni, con informativa")
trova("creata da Marco Giannini"); foto("informazioni")
for etichetta, atteso in (("Visita il blog", "www.marcosbox.com"), ("Scrivi a info@", "mailto:info@marcosbox.com")):
    sh("logcat", "-c"); tocca(etichetta); time.sleep(3)
    righe = [r for r in sh("logcat", "-d").splitlines() if "START u0" in r]
    # Android può nascondere l'indirizzo di posta nel registro: basta lo schema mailto.
    assert any(atteso in r or (atteso.startswith("mailto") and "SENDTO" in r) for r in righe), "%s: %s" % (etichetta, righe)
    sh("shell", "input", "keyevent", "4"); time.sleep(2)
    if not any("Scrivi a info@" in t for t in testi()):
        sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity"); time.sleep(1); tocca("Impostazioni"); time.sleep(1)
        for _ in range(6):
            sh("shell", "input", "swipe", "500", "1700", "500", "500", "200"); time.sleep(1)
ok("blog ed email nelle informazioni")

# Chiavi: nome dal modello del telefono e importazione di una chiave PuTTY con passphrase.
sh("push", "app/src/test/resources/chiavi/putty3-ed25519-cifrata.ppk", "/sdcard/Download/prova-putty.ppk")
sh("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file:///sdcard/Download/prova-putty.ppk")
sh("shell", "am", "force-stop", P); sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity"); time.sleep(2)
tocca("Chiavi SSH"); trova("PuTTY (.ppk)"); tocca("Genera chiave"); time.sleep(1); foto("genera-chiave")
modello = sh("shell", "getprop", "ro.product.model").strip()
assert any(modello in t for t in testi()), "Il nome proposto non contiene %s: %s" % (modello, testi())
tocca("Annulla"); ok("nome della chiave dal modello: " + modello)
tocca("Importa chiave"); foto("importa"); tocca("Da un file"); time.sleep(4); foto("selettore")
if not any("prova-putty" in t for t in testi()):
    sh("shell", "input", "tap", "75", "190"); time.sleep(2); foto("cartelle"); tocca("Download", ultimo=True); time.sleep(2)
# La parte pubblica si legge senza passphrase: la passphrase serve solo al momento di collegarsi.
tocca("prova-putty"); time.sleep(2); trova("con passphrase", 30); trova("prova-putty"); foto("chiave-importata")
ok("chiave PuTTY v3 con passphrase importata")

from PIL import Image
for f in sorted(glob.glob("schermate/*.png")):
    b = io.BytesIO(); Image.open(f).convert("RGB").save(b, "JPEG", quality=82)
    t = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(t), 8000):
        print("MINI %s %s" % (os.path.basename(f), t[i:i + 8000]))
