#!/usr/bin/env python3
"""Prova le funzioni della 0.2.0 su un emulatore, contro il server SSH e il finto gestionale del flusso di lavoro."""
import os

src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "prova_emulatore.py")).read()
inizio, fine_prova = src.index("def prova():"), src.index('os.makedirs("schermate"')
exec(src[:inizio])  # stesse funzioni di comando dell'emulatore

API = int(sh("shell", "getprop", "ro.build.version.sdk").strip())
DENS = int(re.findall(r"\d+", sh("shell", "wm", "density"))[-1]) / 160
CASA = "/home/prova"


def server(c):
    return subprocess.run(["sudo", "bash", "-c", c], capture_output=True, text=True).stdout.strip()


def limiti(n):
    return list(map(int, re.findall(r"\d+", n["bounds"])))


def tasto(k):
    sh("shell", "input", "keyevent", str(k)); time.sleep(1)


def scorri(su=True, volte=1):
    w, h = map(int, re.findall(r"(\d+)x(\d+)", sh("shell", "wm", "size"))[-1])
    a, b = (h * 0.62, h * 0.32) if su else (h * 0.35, h * 0.75)
    for _ in range(volte):
        sh("shell", "input", "swipe", str(w // 2), str(int(a)), str(w // 2), str(int(b)), "350"); time.sleep(0.8)


def cerca(testo, volte=14):
    """Scorre la pagina finché il testo sta nella parte alta: più in basso lo coprirebbero pulsanti e tastiera."""
    alto = int(re.findall(r"x(\d+)", sh("shell", "wm", "size"))[-1])
    prima = None
    for _ in range(volte):
        t = [n for n in nodi() if testo.lower() in ((n.get("text") or "") + "|" + (n.get("content-desc") or "")).lower()]
        dove = limiti(t[0])[1] if t else None
        if t and (dove < alto * 0.6 or dove == prima):
            return t[0]
        prima = dove
        scorri()
    return trova(testo, 2)


def campo(etichetta, testo, pulisci=False):
    """Scrive nel campo che sta sotto un'etichetta."""
    a, b, c, d = limiti(cerca(etichetta))
    sh("shell", "input", "tap", str(a + int(60 * DENS)), str(d + int(28 * DENS))); time.sleep(1)
    if pulisci:
        sh("shell", "input", "keyevent", *["67"] * 25)
    scrivi(testo); time.sleep(0.5)


def chiudi_tastiera():
    if "mInputShown=true" in sh("shell", "dumpsys", "input_method"):
        tasto(4)


def apri(azione=None, *extra):
    sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity", *(["-a", azione] if azione else []), *extra); time.sleep(2)


def lista():
    """Torna all'elenco degli host, da qualunque schermata."""
    for _ in range(5):
        sh("shell", "am", "start", "-n", P + "/.ui.MainActivity", "--activity-clear-top", "--activity-single-top")
        # Indietro solo se serve davvero: nella vista guidata farebbe uscire dalla sezione.
        for _ in range(6):
            time.sleep(1.5)
            if any("Search or type" in t or "No saved hosts" in t for t in testi()):
                return
        tasto(4)


def tutto_schermo():
    tocca("More actions"); tocca("Full screen"); time.sleep(2)
    if any(t.lower() == "got it" for t in testi()):  # spiegazione che Android mostra la prima volta
        tocca("Got it")
    foto_n = [n for n in nodi() if n.get("content-desc") == "Exit full screen"]
    assert foto_n, "Manca il pulsante per uscire"
    assert limiti(foto_n[0])[1] <= 12 * DENS, "Resta una striscia vuota in alto: %s" % foto_n[0]["bounds"]


def menu_host(nome):
    """Apre il menu ⋮ della scheda di un host."""
    y = limiti([n for n in nodi() if n.get("text") == nome][-1])[1]
    altri = [n for n in nodi() if n.get("content-desc") == "More actions"]
    a, b, c, d = limiti(min(altri, key=lambda n: abs(limiti(n)[1] - y)))
    sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(1.5)


def vista(url, prima=False):
    lista()
    sh("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", url)
    tocca("Connect to ")
    if prima:
        tocca("Accept and connect")


def salva_documento():
    """Conferma la finestra di Android che chiede dove salvare."""
    time.sleep(4); foto("salva-documento")
    if not any(t.strip().lower() == "save" for t in testi()):
        cartella_download()
    tocca("Save", ultimo=True); time.sleep(3)


def cartella_download():
    n = [x for x in nodi() if "show roots" in (x.get("content-desc") or "").lower()]
    if n:
        a, b, c, d = limiti(n[0]); sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(2)
    voci = [x for x in nodi() if (x.get("text") or "") == "Downloads"]
    if voci:
        a, b, c, d = limiti(voci[0]); sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(2)


def scegli_documento(nome):
    time.sleep(4)
    if not any(nome in t for t in testi()):
        cartella_download()
    foto("scegli-documento")
    # Solo il nome del file: accanto c'è un pulsante che ne apre l'anteprima.
    trova(nome)
    a, b, c, d = limiti([n for n in nodi() if (n.get("text") or "").startswith(nome)][0])
    sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(4)


def prepara():
    server("rm -rf %s/archivio; mkdir -p %s/archivio/vuota; echo contenuto-di-prova > %s/archivio/leggimi.txt; seq 1 200000 > '%s/archivio/con spazio*.txt'; chown -R prova: %s/archivio" % ((CASA,) * 5))
    sh("install", "-r", "app/build/outputs/apk/github/release/app-github-release.apk", check=True)
    sh("shell", "pm", "grant", P, "android.permission.POST_NOTIFICATIONS")
    apri(); trova("No saved hosts")


def prova_1():
    # modulo dell'host: campi interi, gruppo, password
    tocca("Add host"); time.sleep(1); chiudi_tastiera(); foto("nuovo-host")
    altezze = {}
    for n in nodi():
        if n.get("class") == "android.widget.EditText":
            a, b, c, d = limiti(n); altezze[n.get("text") or str(b)] = d - b
    assert len(set(altezze.values())) == 1, "Campi di altezza diversa, quindi tagliati: %s" % altezze
    ok("campi interi, tutti alti %s" % set(altezze.values()))
    campo("Host or IP address", "10.0.2.2"); campo("User", "prova"); chiudi_tastiera()
    campo("Name", "Server"); chiudi_tastiera(); campo("Group", "Lavoro"); chiudi_tastiera()
    campo("Password", "prova"); chiudi_tastiera(); foto("host-compilato"); tocca("Save", ultimo=True)
    trova("Lavoro  (1)"); foto("gruppo"); tocca("Lavoro  (1)")
    assert not any(t == "Server" for t in testi()), "Il gruppo non si è chiuso"
    tocca("Lavoro  (1)"); ok("gruppi")

    tocca("Server"); tocca("Accept and connect"); time.sleep(4); comando("novita"); ok("password salvata")


def prova_2():
    # ricerca
    scrivi("clear; seq 1 400 | sed s/^/riga-/"); tasto(66); time.sleep(2)
    tocca("More actions"); tocca("Search"); scrivi("RIGA-12"); time.sleep(1.5); foto("ricerca")
    trova("11/11"); tocca("Previous match"); trova("10/11"); tocca("Close", ultimo=True); ok("ricerca nella cronologia")
    chiudi_tastiera()


def prova_3():
    # file
    tocca("More actions"); tocca("Server files"); trova("archivio", 25); tocca("archivio"); trova("leggimi.txt"); foto("file")
    tocca("New folder"); scrivi("nuova"); tocca("OK", ultimo=True); trova("nuova")
    assert server("test -d %s/archivio/nuova && echo si" % CASA) == "si"
    tocca("con spazio*.txt"); tocca("Download"); salva_documento(); trova("leggimi.txt", 40); time.sleep(2)
    scaricato = sh("shell", "ls /sdcard/Download/")
    nome = [r for r in scaricato.splitlines() if "con spazio" in r]
    assert nome, "File non scaricato: %s" % scaricato
    somma = sh("shell", "md5sum '/sdcard/Download/%s'" % nome[0]).split()[0]
    assert somma == server("md5sum '%s/archivio/con spazio*.txt'" % CASA).split()[0], "Il file scaricato è diverso"
    ok("scarica un file, identico")
    open("/tmp/da-caricare.txt", "w").write("salve\n" * 50000)
    sh("push", "/tmp/da-caricare.txt", "/sdcard/Download/da-caricare.txt")
    sh("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file:///sdcard/Download/da-caricare.txt")
    for giro in range(2):
        tocca("Upload"); scegli_documento("da-caricare")
        if giro:
            tocca("Replace", ultimo=True)
        trova("da-caricare", 40); time.sleep(3)
    assert server("cat %s/archivio/da-caricare.txt | md5sum" % CASA) == subprocess.run("md5sum < /tmp/da-caricare.txt", shell=True, capture_output=True, text=True).stdout.strip()
    assert ".boxshell" not in server("ls -A %s/archivio" % CASA), "È rimasto un file provvisorio"
    ok("carica e sostituisce un file, identico")
    tocca("leggimi.txt"); tocca("Delete"); tocca("Delete", ultimo=True); time.sleep(3)
    assert "leggimi" not in server("ls %s/archivio" % CASA); ok("elimina un file"); foto("file-dopo")
    lista()


def prova_4():
    # comandi con nome
    tocca("Settings"); cerca("Add snippet"); tocca("Add snippet")
    campo("Name (optional)", "Spazio"); campo("Command", "df"); chiudi_tastiera(); foto("comando"); tocca("Save", ultimo=True)
    cerca("Spazio"); foto("comandi"); ok("comando con nome"); lista()


def prova_5():
    # mosh
    menu_host("Server"); tocca("Duplicate"); trova("Server (copy)")
    menu_host("Server (copy)"); tocca("Edit"); time.sleep(1); chiudi_tastiera(); campo("Name", "Mosh", pulisci=True); chiudi_tastiera()
    cerca("Use Mosh"); tocca("Use Mosh"); cerca("Connect on startup"); tocca("Connect on startup"); foto("mosh-opzioni"); tocca("Save", ultimo=True)
    trova("Mosh"); sh("shell", "am", "force-stop", P); time.sleep(2)
    apri("android.intent.action.MAIN"); time.sleep(8); foto("mosh")
    comando("mosh", 40); assert "mosh-server" in server("ps ax"), "mosh-server non è attivo"
    ok("collegamento all'avvio, con mosh")
    # Il server tace e poi torna: la sessione deve restare la stessa.
    scrivi("export SEGNO=vivo"); tasto(66); time.sleep(1)
    server("pkill -STOP mosh-server"); time.sleep(12); foto("mosh-muto")
    trova("No reply from the server"); scrivi("echo $SEGNO > %s-segno" % SEGNO); tasto(66)  # si scrive anche senza rete
    server("pkill -CONT mosh-server"); time.sleep(6)
    assert not any("No reply" in t for t in testi()), "Il contatto non è tornato"
    assert server("cat %s-segno" % SEGNO) == "vivo", "La sessione Mosh non è la stessa di prima"
    ok("mosh riprende dopo la caduta della rete")
    tocca("More actions"); tocca("Disconnect"); time.sleep(3)
    assert "mosh-server" not in server("ps ax | grep -v grep | grep -v defunct"), "mosh-server è rimasto attivo"
    ok("mosh chiude anche il server")


def prova_6():
    # scorciatoie
    s = sh("shell", "dumpsys", "shortcut")
    assert "OPEN_HOST" in s and "Mosh" in s, "Scorciatoie assenti"; ok("scorciatoie dell'icona")


def prova_7():
    # suoni del magazzino
    lista(); tocca("Settings"); cerca("Sounds in guided view"); tocca("Sounds in guided view"); lista()
    sh("logcat", "-c"); vista("telnet://10.0.2.2:2424"); trova("Cambio operatore"); tocca("Inventario"); trova("Giacenza"); time.sleep(3)
    prima = sh("shell", "dumpsys", "vibrator" if API < 31 else "vibrator_manager")
    scrivi("1248"); time.sleep(1); tocca("Enter", ultimo=True); trova("ERRORE"); time.sleep(3)
    dopo = sh("shell", "dumpsys", "vibrator" if API < 31 else "vibrator_manager")
    assert dopo != prima, "Nessuna vibrazione dopo l'errore"; ok("suono e vibrazione dopo un errore"); foto("errore-suono")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def prova_8():
    # backup: crea, cancella tutto, ripristina
    lista(); tocca("Settings"); cerca("Create backup"); foto("backup"); tocca("Create backup")
    campo("Backup password", "pass-lunga-1"); campo("Repeat the password", "pass-lunga-1"); chiudi_tastiera(); foto("backup-password")
    tocca("Continue", ultimo=True); salva_documento(); trova("Backup created", 40); tocca("OK", ultimo=True)
    n = [r for r in sh("shell", "ls /sdcard/Download/").splitlines() if ".boxshell" in r]
    assert n, "Backup non trovato"
    sh("pull", "/sdcard/Download/" + n[0].strip(), "/tmp/copia.boxshell"); d = open("/tmp/copia.boxshell", "rb").read()
    assert d.startswith(b"BOXSHELL") and b"10.0.2.2" not in d, "Il backup non è cifrato"
    sh("shell", "pm", "clear", P); time.sleep(1); sh("shell", "pm", "grant", P, "android.permission.POST_NOTIFICATIONS")
    apri(); trova("No saved hosts"); tocca("Settings"); cerca("Restore backup"); tocca("Restore backup"); scegli_documento("BoxShell-")
    campo("Backup password", "sbagliata1"); chiudi_tastiera(); tocca("Restore backup", ultimo=True); trova("Wrong password", 40)
    campo("Wrong password", "pass-lunga-1"); chiudi_tastiera(); tocca("Restore backup", ultimo=True); trova("Backup restored", 40); foto("ripristinato"); tocca("OK", ultimo=True)
    lista(); tocca("Server"); time.sleep(6); comando("ripristino", 30); ok("backup ripristinato, password compresa")
    tocca("More actions"); tocca("Disconnect")


def prova_9():
    # blocco
    sh("shell", "locksettings", "set-pin", "1234"); time.sleep(1); lista(); tocca("Settings")
    cerca("Lock with fingerprint"); tocca("Lock with fingerprint"); time.sleep(1); foto("blocco")
    sh("shell", "am", "force-stop", P); apri(); time.sleep(3); foto("bloccata")
    assert not any("Server" == t for t in testi()), "L'elenco si vede anche con l'app bloccata"
    if not any("PIN" in t for t in testi()) and any("Unlock" in t for t in testi()):
        tocca("Unlock"); time.sleep(2)
    if any("use pin" in t.lower() for t in testi()):
        tocca("Use PIN")
    time.sleep(1); sh("shell", "input", "text", "1234"); tasto(66); time.sleep(3); foto("sbloccata")
    trova("Server"); ok("blocco con PIN")
    sh("shell", "locksettings", "clear", "--old", "1234")


def prova_indietro():
    lista(); vista("telnet://10.0.2.2:2424"); trova("Cambio operatore"); time.sleep(1)
    assert testi().count("Back") == 1, "Indietro compare anche nel menu principale"
    tocca("Inventario"); trova("Giacenza"); time.sleep(1); foto("indietro"); tocca("Back", ultimo=True); trova("Cambio operatore")
    ok("indietro con il tasto indicato dallo schermo")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(4); trova("Which key goes back?", 10); foto("indietro-scelta")
    tocca("0 + Enter"); trova("Cambio operatore"); ok("indietro con il tasto scelto")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(4); trova("Cambio operatore"); ok("il tasto scelto resta memorizzato")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def prova_esc():
    lista(); vista("telnet://10.0.2.2:2426"); trova("Cambio operatore"); time.sleep(1)
    tocca("Utility"); trova("Ristampa"); time.sleep(1); tocca("Esc"); trova("Cambio operatore"); ok("Esc sullo schermo, server senza eco")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(111); trova("Cambio operatore"); ok("Esc della tastiera, server senza eco")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tocca("Back", ultimo=True); trova("Cambio operatore"); ok("Indietro, server senza eco")
    time.sleep(1); tocca("Inventario"); trova("Giacenza"); time.sleep(1); tocca("F3"); trova("Cambio operatore"); ok("tasti funzione, server senza eco")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def prova():"), src.index('os.makedirs("schermate"')
exec(src[:inizio])  # stesse funzioni di comando dell'emulatore

API = int(sh("shell", "getprop", "ro.build.version.sdk").strip())
DENS = int(re.findall(r"\d+", sh("shell", "wm", "density"))[-1]) / 160
CASA = "/home/prova"


def server(c):
    return subprocess.run(["sudo", "bash", "-c", c], capture_output=True, text=True).stdout.strip()


def limiti(n):
    return list(map(int, re.findall(r"\d+", n["bounds"])))


def tasto(k):
    sh("shell", "input", "keyevent", str(k)); time.sleep(1)


def scorri(su=True, volte=1):
    w, h = map(int, re.findall(r"(\d+)x(\d+)", sh("shell", "wm", "size"))[-1])
    a, b = (h * 0.62, h * 0.32) if su else (h * 0.35, h * 0.75)
    for _ in range(volte):
        sh("shell", "input", "swipe", str(w // 2), str(int(a)), str(w // 2), str(int(b)), "350"); time.sleep(0.8)


def cerca(testo, volte=14):
    """Scorre la pagina finché il testo sta nella parte alta: più in basso lo coprirebbero pulsanti e tastiera."""
    alto = int(re.findall(r"x(\d+)", sh("shell", "wm", "size"))[-1])
    prima = None
    for _ in range(volte):
        t = [n for n in nodi() if testo.lower() in ((n.get("text") or "") + "|" + (n.get("content-desc") or "")).lower()]
        dove = limiti(t[0])[1] if t else None
        if t and (dove < alto * 0.6 or dove == prima):
            return t[0]
        prima = dove
        scorri()
    return trova(testo, 2)


def campo(etichetta, testo, pulisci=False):
    """Scrive nel campo che sta sotto un'etichetta."""
    a, b, c, d = limiti(cerca(etichetta))
    sh("shell", "input", "tap", str(a + int(60 * DENS)), str(d + int(28 * DENS))); time.sleep(1)
    if pulisci:
        sh("shell", "input", "keyevent", *["67"] * 25)
    scrivi(testo); time.sleep(0.5)


def chiudi_tastiera():
    if "mInputShown=true" in sh("shell", "dumpsys", "input_method"):
        tasto(4)


def apri(azione=None, *extra):
    sh("shell", "am", "start", "-W", "-n", P + "/.ui.MainActivity", *(["-a", azione] if azione else []), *extra); time.sleep(2)


def lista():
    """Torna all'elenco degli host, da qualunque schermata."""
    for _ in range(5):
        sh("shell", "am", "start", "-n", P + "/.ui.MainActivity", "--activity-clear-top", "--activity-single-top")
        # Indietro solo se serve davvero: nella vista guidata farebbe uscire dalla sezione.
        for _ in range(6):
            time.sleep(1.5)
            if any("Search or type" in t or "No saved hosts" in t for t in testi()):
                return
        tasto(4)


def tutto_schermo():
    tocca("More actions"); tocca("Full screen"); time.sleep(2)
    if any(t.lower() == "got it" for t in testi()):  # spiegazione che Android mostra la prima volta
        tocca("Got it")
    foto_n = [n for n in nodi() if n.get("content-desc") == "Exit full screen"]
    assert foto_n, "Manca il pulsante per uscire"
    assert limiti(foto_n[0])[1] <= 12 * DENS, "Resta una striscia vuota in alto: %s" % foto_n[0]["bounds"]


def menu_host(nome):
    """Apre il menu ⋮ della scheda di un host."""
    y = limiti([n for n in nodi() if n.get("text") == nome][-1])[1]
    altri = [n for n in nodi() if n.get("content-desc") == "More actions"]
    a, b, c, d = limiti(min(altri, key=lambda n: abs(limiti(n)[1] - y)))
    sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(1.5)


def vista(url, prima=False):
    lista()
    sh("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", url)
    tocca("Connect to ")
    if prima:
        tocca("Accept and connect")


def salva_documento():
    """Conferma la finestra di Android che chiede dove salvare."""
    time.sleep(4); foto("salva-documento")
    if not any(t.strip().lower() == "save" for t in testi()):
        cartella_download()
    tocca("Save", ultimo=True); time.sleep(3)


def cartella_download():
    n = [x for x in nodi() if "show roots" in (x.get("content-desc") or "").lower()]
    if n:
        a, b, c, d = limiti(n[0]); sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(2)
    voci = [x for x in nodi() if (x.get("text") or "") == "Downloads"]
    if voci:
        a, b, c, d = limiti(voci[0]); sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(2)


def scegli_documento(nome):
    time.sleep(4)
    if not any(nome in t for t in testi()):
        cartella_download()
    foto("scegli-documento")
    # Solo il nome del file: accanto c'è un pulsante che ne apre l'anteprima.
    trova(nome)
    a, b, c, d = limiti([n for n in nodi() if (n.get("text") or "").startswith(nome)][0])
    sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(4)


def prepara():
    server("rm -rf %s/archivio; mkdir -p %s/archivio/vuota; echo contenuto-di-prova > %s/archivio/leggimi.txt; seq 1 200000 > '%s/archivio/con spazio*.txt'; chown -R prova: %s/archivio" % ((CASA,) * 5))
    sh("install", "-r", "app/build/outputs/apk/github/release/app-github-release.apk", check=True)
    sh("shell", "pm", "grant", P, "android.permission.POST_NOTIFICATIONS")
    apri(); trova("No saved hosts")


def prova_1():
    # modulo dell'host: campi interi, gruppo, password
    tocca("Add host"); time.sleep(1); chiudi_tastiera(); foto("nuovo-host")
    altezze = {}
    for n in nodi():
        if n.get("class") == "android.widget.EditText":
            a, b, c, d = limiti(n); altezze[n.get("text") or str(b)] = d - b
    assert len(set(altezze.values())) == 1, "Campi di altezza diversa, quindi tagliati: %s" % altezze
    ok("campi interi, tutti alti %s" % set(altezze.values()))
    campo("Host or IP address", "10.0.2.2"); campo("User", "prova"); chiudi_tastiera()
    campo("Name", "Server"); chiudi_tastiera(); campo("Group", "Lavoro"); chiudi_tastiera()
    campo("Password", "prova"); chiudi_tastiera(); foto("host-compilato"); tocca("Save", ultimo=True)
    trova("Lavoro  (1)"); foto("gruppo"); tocca("Lavoro  (1)")
    assert not any(t == "Server" for t in testi()), "Il gruppo non si è chiuso"
    tocca("Lavoro  (1)"); ok("gruppi")

    tocca("Server"); tocca("Accept and connect"); time.sleep(4); comando("novita"); ok("password salvata")


def prova_2():
    # ricerca
    scrivi("clear; seq 1 400 | sed s/^/riga-/"); tasto(66); time.sleep(2)
    tocca("More actions"); tocca("Search"); scrivi("RIGA-12"); time.sleep(1.5); foto("ricerca")
    trova("11/11"); tocca("Previous match"); trova("10/11"); tocca("Close", ultimo=True); ok("ricerca nella cronologia")
    chiudi_tastiera()


def prova_3():
    # file
    tocca("More actions"); tocca("Server files"); trova("archivio", 25); tocca("archivio"); trova("leggimi.txt"); foto("file")
    tocca("New folder"); scrivi("nuova"); tocca("OK", ultimo=True); trova("nuova")
    assert server("test -d %s/archivio/nuova && echo si" % CASA) == "si"
    tocca("con spazio*.txt"); tocca("Download"); salva_documento(); trova("leggimi.txt", 40); time.sleep(2)
    scaricato = sh("shell", "ls /sdcard/Download/")
    nome = [r for r in scaricato.splitlines() if "con spazio" in r]
    assert nome, "File non scaricato: %s" % scaricato
    somma = sh("shell", "md5sum '/sdcard/Download/%s'" % nome[0]).split()[0]
    assert somma == server("md5sum '%s/archivio/con spazio*.txt'" % CASA).split()[0], "Il file scaricato è diverso"
    ok("scarica un file, identico")
    open("/tmp/da-caricare.txt", "w").write("salve\n" * 50000)
    sh("push", "/tmp/da-caricare.txt", "/sdcard/Download/da-caricare.txt")
    sh("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file:///sdcard/Download/da-caricare.txt")
    for giro in range(2):
        tocca("Upload"); scegli_documento("da-caricare")
        if giro:
            tocca("Replace", ultimo=True)
        trova("da-caricare", 40); time.sleep(3)
    assert server("cat %s/archivio/da-caricare.txt | md5sum" % CASA) == subprocess.run("md5sum < /tmp/da-caricare.txt", shell=True, capture_output=True, text=True).stdout.strip()
    assert ".boxshell" not in server("ls -A %s/archivio" % CASA), "È rimasto un file provvisorio"
    ok("carica e sostituisce un file, identico")
    tocca("leggimi.txt"); tocca("Delete"); tocca("Delete", ultimo=True); time.sleep(3)
    assert "leggimi" not in server("ls %s/archivio" % CASA); ok("elimina un file"); foto("file-dopo")
    lista()


def prova_4():
    # comandi con nome
    tocca("Settings"); cerca("Add snippet"); tocca("Add snippet")
    campo("Name (optional)", "Spazio"); campo("Command", "df"); chiudi_tastiera(); foto("comando"); tocca("Save", ultimo=True)
    cerca("Spazio"); foto("comandi"); ok("comando con nome"); lista()


def prova_5():
    # mosh
    menu_host("Server"); tocca("Duplicate"); trova("Server (copy)")
    menu_host("Server (copy)"); tocca("Edit"); time.sleep(1); chiudi_tastiera(); campo("Name", "Mosh", pulisci=True); chiudi_tastiera()
    cerca("Use Mosh"); tocca("Use Mosh"); cerca("Connect on startup"); tocca("Connect on startup"); foto("mosh-opzioni"); tocca("Save", ultimo=True)
    trova("Mosh"); sh("shell", "am", "force-stop", P); time.sleep(2)
    apri("android.intent.action.MAIN"); time.sleep(8); foto("mosh")
    comando("mosh", 40); assert "mosh-server" in server("ps ax"), "mosh-server non è attivo"
    ok("collegamento all'avvio, con mosh")
    # Il server tace e poi torna: la sessione deve restare la stessa.
    scrivi("export SEGNO=vivo"); tasto(66); time.sleep(1)
    server("pkill -STOP mosh-server"); time.sleep(12); foto("mosh-muto")
    trova("No reply from the server"); scrivi("echo $SEGNO > %s-segno" % SEGNO); tasto(66)  # si scrive anche senza rete
    server("pkill -CONT mosh-server"); time.sleep(6)
    assert not any("No reply" in t for t in testi()), "Il contatto non è tornato"
    assert server("cat %s-segno" % SEGNO) == "vivo", "La sessione Mosh non è la stessa di prima"
    ok("mosh riprende dopo la caduta della rete")
    tocca("More actions"); tocca("Disconnect"); time.sleep(3)
    assert "mosh-server" not in server("ps ax | grep -v grep | grep -v defunct"), "mosh-server è rimasto attivo"
    ok("mosh chiude anche il server")


def prova_6():
    # scorciatoie
    s = sh("shell", "dumpsys", "shortcut")
    assert "OPEN_HOST" in s and "Mosh" in s, "Scorciatoie assenti"; ok("scorciatoie dell'icona")


def prova_7():
    # suoni del magazzino
    lista(); tocca("Settings"); cerca("Sounds in guided view"); tocca("Sounds in guided view"); lista()
    sh("logcat", "-c"); vista("telnet://10.0.2.2:2424"); trova("Cambio operatore"); tocca("Inventario"); trova("Giacenza"); time.sleep(3)
    prima = sh("shell", "dumpsys", "vibrator" if API < 31 else "vibrator_manager")
    scrivi("1248"); time.sleep(1); tocca("Enter", ultimo=True); trova("ERRORE"); time.sleep(3)
    dopo = sh("shell", "dumpsys", "vibrator" if API < 31 else "vibrator_manager")
    assert dopo != prima, "Nessuna vibrazione dopo l'errore"; ok("suono e vibrazione dopo un errore"); foto("errore-suono")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def prova_8():
    # backup: crea, cancella tutto, ripristina
    lista(); tocca("Settings"); cerca("Create backup"); foto("backup"); tocca("Create backup")
    campo("Backup password", "pass-lunga-1"); campo("Repeat the password", "pass-lunga-1"); chiudi_tastiera(); foto("backup-password")
    tocca("Continue", ultimo=True); salva_documento(); trova("Backup created", 40); tocca("OK", ultimo=True)
    n = [r for r in sh("shell", "ls /sdcard/Download/").splitlines() if ".boxshell" in r]
    assert n, "Backup non trovato"
    sh("pull", "/sdcard/Download/" + n[0].strip(), "/tmp/copia.boxshell"); d = open("/tmp/copia.boxshell", "rb").read()
    assert d.startswith(b"BOXSHELL") and b"10.0.2.2" not in d, "Il backup non è cifrato"
    sh("shell", "pm", "clear", P); time.sleep(1); sh("shell", "pm", "grant", P, "android.permission.POST_NOTIFICATIONS")
    apri(); trova("No saved hosts"); tocca("Settings"); cerca("Restore backup"); tocca("Restore backup"); scegli_documento("BoxShell-")
    campo("Backup password", "sbagliata1"); chiudi_tastiera(); tocca("Restore backup", ultimo=True); trova("Wrong password", 40)
    campo("Wrong password", "pass-lunga-1"); chiudi_tastiera(); tocca("Restore backup", ultimo=True); trova("Backup restored", 40); foto("ripristinato"); tocca("OK", ultimo=True)
    lista(); tocca("Server"); time.sleep(6); comando("ripristino", 30); ok("backup ripristinato, password compresa")
    tocca("More actions"); tocca("Disconnect")


def prova_9():
    # blocco
    sh("shell", "locksettings", "set-pin", "1234"); time.sleep(1); lista(); tocca("Settings")
    cerca("Lock with fingerprint"); tocca("Lock with fingerprint"); time.sleep(1); foto("blocco")
    sh("shell", "am", "force-stop", P); apri(); time.sleep(3); foto("bloccata")
    assert not any("Server" == t for t in testi()), "L'elenco si vede anche con l'app bloccata"
    if not any("PIN" in t for t in testi()) and any("Unlock" in t for t in testi()):
        tocca("Unlock"); time.sleep(2)
    if any("use pin" in t.lower() for t in testi()):
        tocca("Use PIN")
    time.sleep(1); sh("shell", "input", "text", "1234"); tasto(66); time.sleep(3); foto("sbloccata")
    trova("Server"); ok("blocco con PIN")
    sh("shell", "locksettings", "clear", "--old", "1234")


def prova_indietro():
    lista(); vista("telnet://10.0.2.2:2424"); trova("Cambio operatore"); time.sleep(1)
    assert testi().count("Back") == 1, "Indietro compare anche nel menu principale"
    tocca("Inventario"); trova("Giacenza"); time.sleep(1); foto("indietro"); tocca("Back", ultimo=True); trova("Cambio operatore")
    ok("indietro con il tasto indicato dallo schermo")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(4); trova("Which key goes back?", 10); foto("indietro-scelta")
    tocca("0 + Enter"); trova("Cambio operatore"); ok("indietro con il tasto scelto")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(4); trova("Cambio operatore"); ok("il tasto scelto resta memorizzato")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def prova_esc():
    lista(); vista("telnet://10.0.2.2:2426"); trova("Cambio operatore"); time.sleep(1)
    tocca("Utility"); trova("Ristampa"); time.sleep(1); tocca("Esc"); trova("Cambio operatore"); ok("Esc sullo schermo, server senza eco")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(111); trova("Cambio operatore"); ok("Esc della tastiera, server senza eco")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tocca("Back", ultimo=True); trova("Cambio operatore"); ok("Indietro, server senza eco")
    time.sleep(1); tocca("Inventario"); trova("Giacenza"); time.sleep(1); tocca("F3"); trova("Cambio operatore"); ok("tasti funzione, server senza eco")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def prova_vista():
    lista(); vista("telnet://10.0.2.2:2426"); trova("Cambio operatore"); time.sleep(1)
    tocca("Magazzino", ultimo=True); trova("Sposta articolo"); time.sleep(1); foto("icone")
    tutto_schermo(); foto("tutto-schermo")
    assert not any("More actions" in t for t in testi()), "Le barre ci sono ancora"
    ok("tutto schermo, vista guidata")
    tocca("Exit full screen"); trova("More actions"); ok("uscita dal tutto schermo")
    lista(); tocca("Settings"); cerca("Guided, with buttons"); tocca("Guided, with buttons"); foto("scelta-vista"); tocca("Classic, terminal only"); time.sleep(1)
    lista(); tocca("Connected"); time.sleep(2); foto("classica")
    assert not any("Sposta articolo" == t for t in testi()), "I pulsanti ci sono ancora"
    ok("vista classica")
    tutto_schermo(); foto("classica-tutto-schermo"); tocca("Exit full screen")
    tocca("Guided view"); trova("Sposta articolo"); ok("ritorno alla vista guidata")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def prova():
    """Se una parte non riesce si passa alla successiva: un solo giro mostra tutti i problemi."""
    prepara()
    errori = []
    for titolo, f in PARTI:
        try:
            f()
        except (SystemExit, AssertionError, IndexError, ValueError) as e:
            foto("errore-" + f.__name__)
            errori.append(titolo)
            print("ERRORE  [%s] %s: %s" % (titolo, type(e).__name__, e), flush=True)
            server("pkill -CONT mosh-server")
            sh("shell", "am", "force-stop", P); lista()
    if errori:
        raise SystemExit("Parti non riuscite: " + ", ".join(errori))


PARTI = [
    ("vista", prova_vista),
    ("esc", prova_esc),
    ("indietro", prova_indietro),
    ("modulo dell'host: campi interi, gruppo, password", prova_1),
    ("ricerca", prova_2),
    ("file", prova_3),
    ("comandi con nome", prova_4),
    ("mosh", prova_5),
    ("scorciatoie", prova_6),
    ("suoni del magazzino", prova_7),
    ("backup: crea, cancella tutto, ripristina", prova_8),
    ("blocco", prova_9),
]

exec(src[fine_prova:])
