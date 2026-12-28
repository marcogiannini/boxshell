#!/usr/bin/env python3
"""Usa l'app sull'emulatore come farebbe una persona e controlla il risultato sul server SSH del computer.

Si aspetta un utente «prova» con password «prova» sul computer, che l'emulatore vede come 10.0.2.2.
Le schermate finiscono in schermate/.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

P = "com.marcosbox.boxshell"
SEGNO = "/tmp/boxshell-prova"


def sh(*a, check=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=90)
    out = (r.stdout + r.stderr).decode("utf-8", "replace")
    if check and r.returncode:
        raise SystemExit("adb %s: %s" % (" ".join(a), out))
    return out


def nodi():
    for _ in range(5):
        sh("shell", "rm", "-f", "/sdcard/ui.xml")
        sh("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        x = subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True).stdout.decode("utf-8", "replace")
        if x.startswith("<?xml"):
            return [n.attrib for n in ET.fromstring(x).iter("node")]
        time.sleep(1)
    return []


def testi():
    return [n.get("text") or n.get("content-desc") for n in nodi() if n.get("text") or n.get("content-desc")]


def trova(testo, secondi=20, ultimo=False):
    fine = time.time() + secondi
    while time.time() < fine:
        t = [n for n in nodi() if testo.lower() in (n.get("text") or "").lower() or testo.lower() in (n.get("content-desc") or "").lower()]
        if t:
            return t[-1 if ultimo else 0]
        time.sleep(1)
    foto("errore")
    raise SystemExit("Non trovo «%s». Sullo schermo: %s" % (testo, testi()))


def tocca(testo, **k):
    n = trova(testo, **k)
    a, b, c, d = map(int, re.findall(r"\d+", n["bounds"]))
    sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2))
    time.sleep(1.5)


def scrivi(t):
    # Gli apici servono alla shell dell'emulatore, che altrimenti interpreta > e |.
    sh("shell", "input text '%s'" % t.replace(" ", "%s"))


numero = 0


def foto(nome):
    global numero
    numero += 1
    with open("schermate/%02d-%s.png" % (numero, nome), "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)


def colori():
    """I colori più presenti sullo schermo, dal più comune."""
    import collections
    import struct
    d = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
    w, h = struct.unpack_from("<II", d)
    px = d[len(d) - w * h * 4:]
    c = collections.Counter(px[i:i + 3] for i in range(0, len(px), 4))
    return [k.hex().upper() for k, _ in c.most_common(12)]


def comando(nome, secondi=20):
    """Scrive un comando nel terminale e aspetta che il server lo abbia eseguito."""
    f = "%s-%s" % (SEGNO, nome)
    scrivi("stty size > " + f)
    sh("shell", "input", "keyevent", "66")
    fine = time.time() + secondi
    ancora = time.time() + 12
    while time.time() < fine:
        if time.time() > ancora:
            # La rete dell'emulatore a volte cade: quello che si scrive durante la riconnessione va perso.
            print("..  «%s»: riscrivo il comando" % nome, flush=True)
            scrivi("stty size > " + f)
            sh("shell", "input", "keyevent", "66")
            ancora = fine
        r = subprocess.run(["sudo", "cat", f], capture_output=True, text=True)
        if r.returncode == 0 and r.stdout.strip():
            return r.stdout.strip()
        time.sleep(0.5)
    foto("errore")
    raise SystemExit("Il comando «%s» non è arrivato al server. Sullo schermo: %s" % (nome, testi()))


def ok(s):
    print("OK  " + s, flush=True)


def prova():
    sh("install", "-r", "app/build/outputs/apk/github/release/app-github-release.apk", check=True)
    sh("shell", "pm", "grant", P, "android.permission.POST_NOTIFICATIONS")
    sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity")
    trova("No saved hosts"); foto("elenco-vuoto"); c = colori()
    assert "131519" in c and "FF8A1F" in c, "Colori inattesi: %s" % c
    ok("avvio, colori di Marco's Box")

    sh("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", "ssh://prova@10.0.2.2")
    tocca("Connect to prova@10.0.2.2")
    trova("First connection"); foto("chiave-server")
    tocca("Accept and connect")
    trova("Password for prova"); scrivi("prova"); foto("password")
    tocca("Connect", ultimo=True)
    time.sleep(4)
    misura = comando("login"); foto("terminale"); ok("login e comando, terminale %s" % misura)

    scrivi("ls --color=always -la /etc | head -40"); sh("shell", "input", "keyevent", "66"); time.sleep(2); foto("colori")
    sh("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    sh("shell", "settings", "put", "system", "user_rotation", "1"); time.sleep(4)
    girato = comando("orizzontale"); foto("orizzontale")
    assert girato != misura, "La rotazione non ha cambiato le dimensioni: %s" % girato
    assert int(girato.split()[0]) >= 4, "In orizzontale restano troppo poche righe: %s" % girato
    sh("shell", "settings", "put", "system", "user_rotation", "0"); time.sleep(4); ok("rotazione, terminale %s" % girato)

    sh("shell", "input", "keyevent", "3"); time.sleep(20)
    n = sh("shell", "dumpsys", "activity", "services", P)
    assert "isForeground=true" in n, "Il servizio non è in primo piano:\n" + n[:1500]
    sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity")
    # A seconda della versione si riapre la schermata in cui si era.
    if any(t in ("Open now", "Resume") for t in testi()):
        foto("sessioni"); tocca("prova@10.0.2.2")
    time.sleep(2); comando("sfondo"); ok("sessione viva in background, servizio in primo piano")

    subprocess.run(["sudo", "pkill", "-u", "prova", "sshd"]); time.sleep(8)
    comando("riconnesso", 30); foto("riconnesso"); ok("riconnessione automatica senza richiedere la password")

    tocca("More actions"); foto("menu"); tocca("Disconnect"); trova("Add host"); ok("disconnessione")

    tocca("SSH keys"); tocca("Generate key"); foto("genera"); tocca("Generate key", ultimo=True)
    trova("ssh-ed25519", 30); foto("chiavi"); ok("chiave generata e cifrata nel Keystore")
    sh("shell", "input", "keyevent", "4"); time.sleep(1)
    tocca("Settings"); foto("impostazioni"); trova("Terminal appearance")
    tocca("Dark"); tocca("Light"); time.sleep(3); foto("impostazioni-chiaro"); c = colori()
    assert "F6F7F9" in c, "Il tema chiaro non si applica: %s" % c
    tocca("Light"); tocca("Dark"); time.sleep(3); ok("impostazioni, tema chiaro e scuro")
    for _ in range(7):
        sh("shell", "input", "swipe", "160", "500", "160", "120", "200"); time.sleep(1)
    trova("Donate on Ko-fi"); foto("sostieni"); tocca("Donate on Ko-fi"); time.sleep(3)
    # Si guarda la richiesta e non il browser: quello dell'emulatore con Android 8 si chiude da solo.
    assert any("START u0" in r and "ko-fi.com" in r for r in sh("logcat", "-d").splitlines()), "Il link Ko-fi non è stato aperto"
    sh("shell", "input", "keyevent", "4")
    time.sleep(2)
    if P not in "".join(r for r in sh("shell", "dumpsys", "activity", "activities").splitlines() if "ResumedActivity" in r):
        sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity"); time.sleep(1)
    ok("link per le donazioni")
    if "Search or type user@host" not in testi():
        sh("shell", "input", "keyevent", "4"); time.sleep(1)

    tocca("Add host"); time.sleep(1); scrivi("prova@10.0.2.2"); foto("nuovo-host"); tocca("Save")
    trova("Hosts"); foto("elenco"); tocca("prova@10.0.2.2"); trova("Password for prova"); ok("host salvato, chiave del server ricordata")
    tocca("Cancel", ultimo=True); tocca("Close", ultimo=True)

    trova("Add host"); tocca("Add host"); tocca("SSH"); tocca("Telnet", ultimo=True); foto("nuovo-telnet")
    t = testi()
    assert any("not encrypted" in x for x in t) and "SSH key" not in t, "Modulo Telnet sbagliato: %s" % t
    sh("shell", "input", "keyevent", "4"); time.sleep(1)
    if "Protocol" in testi():  # il primo Indietro ha chiuso solo la tastiera
        sh("shell", "input", "keyevent", "4"); time.sleep(1)
    sh("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", "telnet://10.0.2.2:2323")
    tocca("Connect to telnet://10.0.2.2:2323"); time.sleep(5)
    for x in ("prova", "prova"):
        scrivi(x); sh("shell", "input", "keyevent", "66"); time.sleep(3)
    trova("Terminal"); ok("telnet, terminale %s" % comando("telnet")); foto("telnet")

    for porta, atteso in ((2424, ["'6'", "'\\r'", "SCELTA 6"]), (2425, ["'6'", "SCELTA 6"])):
        sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity")
        sh("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", "telnet://10.0.2.2:%d" % porta)
        tocca("Connect to telnet://10.0.2.2:%d" % porta)
        trova("Cambio operatore"); foto("guidata-menu"); tocca("Inventario")
        trova("Giacenza"); time.sleep(2); foto("guidata-dati")
        righe = [r[6:] for r in open("/tmp/gestionale-%d.log" % porta).read().split("\n")[:-1] if " COMANDO" not in r and " ENTRA" not in r and " ESCE" not in r]
        assert righe == atteso, "Porta %d, il server ha ricevuto %s" % (porta, righe)
        scrivi("1248"); time.sleep(1); foto("guidata-valore"); trova("1248"); tocca("Enter", ultimo=True)
        trova("ERRORE"); foto("guidata-errore")
        assert "QUANTITA 1248" in open("/tmp/gestionale-%d.log" % porta).read()
        ok("vista guidata, scelta e quantità sulla porta %d" % porta)
    tocca("Show the terminal"); foto("guidata-spenta"); assert "Enter" not in testi(); ok("ritorno al terminale")


os.makedirs("schermate", exist_ok=True)
subprocess.run("sudo rm -f %s-*" % SEGNO, shell=True)
esito = 0
try:
    prova()
except (SystemExit, AssertionError, subprocess.TimeoutExpired) as e:
    print("ERRORE  %s" % e, flush=True)
    esito = 1
# Miniature nel registro della prova, per guardarle senza scaricare l'archivio.
if os.environ.get("MINIATURE"):
    import base64
    import glob
    import io
    from PIL import Image
    for f in sorted(glob.glob("schermate/*%s*.png" % os.environ["MINIATURE"].strip("1"))):
        if os.path.getsize(f) < 100:
            continue  # Android non lascia fotografare la richiesta del PIN
        im = Image.open(f).convert("RGB")
        im.thumbnail((400, 640))
        b = io.BytesIO()
        im.save(b, "JPEG", quality=70)
        t = base64.b64encode(b.getvalue()).decode()
        for i in range(0, len(t), 4000):
            print("MINI %s-%s %s" % (sh("shell", "getprop", "ro.build.version.sdk").strip(), os.path.basename(f), t[i:i + 4000]))
log = sh("logcat", "-d")
open("schermate/logcat.txt", "w").write(log)
righe = log.splitlines()
for i, r in enumerate(righe):
    if "FATAL EXCEPTION" in r and any(P in x for x in righe[i:i + 3]):
        print("\n".join(righe[i:i + 30]))
        esito = 1
        break
sys.exit(esito)
