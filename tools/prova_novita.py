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


def esatto(testo):
    """Tocca l'elemento con proprio questo testo."""
    a, b, c, d = limiti([n for n in nodi() if n.get("text") == testo][-1])
    sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); time.sleep(1.5)


def menu(voce):
    """Sceglie dal menu del terminale, scorrendolo se è più lungo dello schermo."""
    tocca("More actions"); time.sleep(1)
    for _ in range(4):
        if any(voce.lower() in t.lower() for t in testi()):
            break
        n = [limiti(x) for x in nodi() if x.get("class") == "android.widget.ListView"]
        a, b, c, d = n[-1]
        sh("shell", "input", "swipe", str((a + c) // 2), str(int(b + (d - b) * 0.8)), str((a + c) // 2), str(int(b + (d - b) * 0.2)), "400"); time.sleep(1)
    tocca(voce); time.sleep(1)


def menu_host(nome):
    """Apre il menu ⋮ della scheda di un host."""
    y = limiti([n for n in nodi() if n.get("text") == nome][-1])[1]
    altri = [n for n in nodi() if n.get("content-desc") == "More actions" and abs(limiti(n)[1] - y) < 80]
    if not altri:  # la riga è tagliata dal bordo dello schermo
        scorri(); y = limiti([n for n in nodi() if n.get("text") == nome][-1])[1]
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
    trova("Lavoro"); tocca("Lavoro"); trova("Server"); foto("gruppo"); esatto("All"); trova("Server"); ok("gruppi")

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
    tocca("Commands"); tocca("Add snippet")
    campo("Name (optional)", "Spazio"); campo("Command", "df"); chiudi_tastiera(); foto("comando"); tocca("Save", ultimo=True)
    cerca("Spazio"); foto("comandi"); ok("comando con nome")
    tocca("Add snippet"); campo("Name (optional)", "Campo"); campo("Command", "echo {cosa} > %s/campo" % CASA); chiudi_tastiera(); tocca("Save", ultimo=True)
    lista(); tocca("Connected"); time.sleep(2); menu("Snippets"); tocca("Campo"); trova("Fill in the command"); scrivi("prova-campo"); foto("comando-campi"); tocca("Run", ultimo=True); time.sleep(2)
    assert server("cat %s/campo" % CASA) == "prova-campo", "Il campo non è stato riempito"
    ok("comando con un campo da completare")
    chiudi_tastiera(); menu("Save text"); salva_documento(); time.sleep(2)
    f = [r for r in sh("shell", "ls /sdcard/Download/").splitlines() if r.startswith("Server-")]
    assert f and "prova@" in sh("shell", "cat '/sdcard/Download/%s'" % f[0].strip()), "Testo non salvato: %s" % f
    ok("testo della sessione salvato in un file")
    lista()


def prova_5():
    # mosh
    menu_host("Server"); tocca("Duplicate"); trova("Server (copy)")
    menu_host("Server (copy)"); tocca("Edit"); time.sleep(1); chiudi_tastiera(); campo("Name", "Mosh", pulisci=True); chiudi_tastiera()
    scorri(su=False, volte=4); protocollo("SSH", "Mosh"); trova("Stays connected")
    cerca("Connect on startup"); tocca("Connect on startup"); foto("mosh-opzioni"); tocca("Save", ultimo=True)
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


def protocollo(da, a):
    """Cambia il protocollo nel modulo dell'host: sono tutti e quattro nella stessa scelta."""
    n = [x for x in nodi() if x.get("text") == da]
    assert n, "Il protocollo non è %s: %s" % (da, testi())
    a1, b, c, d = limiti(n[0]); sh("shell", "input", "tap", str((a1 + c) // 2), str((b + d) // 2)); time.sleep(1.5)
    voci = testi()
    assert all(p in voci for p in ("SSH", "Mosh", "Telnet", "Local")), "Protocolli mancanti: %s" % voci
    tocca(a, ultimo=True)


def schermo_ha(testo, comando_, secondi=15):
    """Esegue un comando nella shell locale e ne cerca il risultato con la ricerca del terminale."""
    scrivi(comando_); tasto(66); time.sleep(1.5)
    tocca("More actions"); tocca("Search"); scrivi(testo); time.sleep(1.5); foto("locale-" + re.sub(r"\W", "", testo))
    trova("1/1", secondi); tocca("Close", ultimo=True); time.sleep(1)


def prova_locale():
    # shell locale: modulo, comandi, Ctrl+C, uscita
    lista(); tocca("Add host"); time.sleep(1); chiudi_tastiera(); protocollo("SSH", "Local"); foto("nuovo-locale")
    t = testi()
    assert any("The Android shell" in x for x in t), "Manca la spiegazione: %s" % t
    assert not any(x in t for x in ("Host or IP address", "User", "Port", "Password", "SSH key")), "Campi di troppo: %s" % t
    tocca("Save", ultimo=True); trova("Local shell"); tocca("Local shell"); time.sleep(3); foto("locale")
    # Il risultato cercato non compare nel comando scritto, così l'eco non inganna.
    schermo_ha("uid=ok", "id | grep -q u0_a && echo uid=o\"\"k")
    schermo_ha("tty=ok", "tty | grep -q /dev/pts && echo tty=o\"\"k")
    schermo_ha("casa=ok", "cd; pwd | grep -q files/home && echo casa=o\"\"k")
    # Android 8 non ha stty: le colonne si chiedono alla shell. 80 sarebbe la misura di partenza, non quella dello schermo.
    schermo_ha("misura=ok", "[ $COLUMNS -ne 80 ] && echo misura=o\"\"k")
    scrivi("sleep 600"); tasto(66); tocca("Control"); scrivi("c"); time.sleep(1)
    schermo_ha("vivo=ok", "echo vivo=o\"\"k"); ok("shell locale, con Ctrl+C")
    tocca("More actions"); assert "Server files" not in testi(), "I file del server non c'entrano"; tasto(4)
    scrivi("exit"); tasto(66); time.sleep(2); lista()
    assert not any(t in ("Resume", "Open now") for t in testi()), "La sessione è rimasta aperta: %s" % testi()
    ok("exit chiude la scheda")
    assert "sleep 600" not in sh("shell", "ps -A -o ARGS"), "È rimasto un processo"
    menu_host("Local shell"); tocca("Delete"); tocca("Delete", ultimo=True); time.sleep(1)
    assert "Local shell" not in testi(), "L'host non è stato eliminato"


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
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(4); time.sleep(3)
    assert not any("Which key" in t for t in testi()), "La scelta del tasto si apre da sola"
    premi_a_lungo("Back"); trova("Which key goes back?", 10); foto("indietro-scelta")
    tocca("0 + Enter"); trova("Cambio operatore"); ok("indietro con il tasto scelto")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(4); trova("Cambio operatore"); ok("il tasto scelto resta memorizzato")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); sh("shell", "input keyevent 4; input keyevent 4; input keyevent 4"); time.sleep(4)
    assert any("Cambio operatore" in t for t in testi()) and not any("Which key" in t for t in testi()), "Indietro ripetuto: %s" % testi()
    ok("indietro premuto tre volte di fila")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def premi_a_lungo(desc):
    n = [x for x in nodi() if x.get("text") == desc][-1]
    a, b, c, d = limiti(n); x, y = str((a + c) // 2), str((b + d) // 2)
    sh("shell", "input", "swipe", x, y, x, y, "900"); time.sleep(1)


def rete(accesa):
    if sh("shell", "getprop", "ro.build.version.sdk").strip() == "26":
        # Qui «svc wifi» non ha effetto: si passa dalla modalità aereo, che chiede i permessi di root.
        sh("root"); time.sleep(4); sh("wait-for-device")
        sh("shell", "settings", "put", "global", "airplane_mode_on", "0" if accesa else "1")
        sh("shell", "am", "broadcast", "-a", "android.intent.action.AIRPLANE_MODE", "--ez", "state", "false" if accesa else "true")
        return
    for r in ("wifi", "data"):
        sh("shell", "svc", r, "enable" if accesa else "disable")


def prova_rete():
    log = lambda: server("cat /tmp/gestionale-2424.log")
    lista(); vista("telnet://10.0.2.2:2424"); trova("Cambio operatore"); time.sleep(1)
    assert any(n.get("content-desc", "").startswith("Network:") for n in nodi()), "Manca l'icona della rete"
    tocca("Magazzino", ultimo=True); trova("Sposta articolo"); time.sleep(1); prima = log().count("SCELTA 1")
    server("touch /tmp/gestionale-cade"); time.sleep(8); trova("Sposta articolo"); foto("ricollegato")
    assert log().count("SCELTA 1") == prima + 1, "Il menu non è stato ripercorso"
    ok("caduta secca: si ricollega e torna al sottomenu")
    scrivi("4"); tasto(66); trova("Cambio operatore"); time.sleep(1); tocca("Inventario"); trova("Giacenza"); time.sleep(1); scrivi("777"); time.sleep(1); q = log().count("QUANTITA")
    server("touch /tmp/gestionale-cade"); time.sleep(8); trova("Giacenza"); foto("ricollegato-dati")
    assert log().count("QUANTITA") == q, "Sono stati reinviati dei dati"
    ok("caduta su una richiesta: ci torna senza reinviare dati")
    tocca("Back", ultimo=True); trova("Cambio operatore"); time.sleep(1); q = log().count("SCELTA")
    server("touch /tmp/gestionale-cade"); time.sleep(8); trova("Cambio operatore")
    assert log().count("SCELTA") == q, "Dal menu principale non doveva scegliere nulla"
    ok("caduta nel menu principale: ci resta")
    tocca("Inventario"); trova("Giacenza"); time.sleep(1)
    rete(False); time.sleep(6); foto("senza-rete"); trova("Network: none"); trova("No network"); trova("Giacenza"); time.sleep(5); rete(True)
    for _ in range(12):
        time.sleep(5)
        t = testi()
        if any("Giacenza" in x for x in t) and not any("No network" in x or "Reconnect" in x for x in t):
            break
    time.sleep(3); foto("rete-tornata"); trova("Giacenza")
    n = [x for x in nodi() if x.get("content-desc", "").startswith("Network:")][-1]; a, b, c, d = limiti(n)
    sh("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2)); trova("Network interruptions"); foto("dettagli-rete"); tocca("Close", ultimo=True)
    print("..  rete: " + log()[-300:].replace("\n", " | "), flush=True)
    ok("rete spenta e riaccesa: torna alla schermata")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1); lista(); foto("home-rete")


def prova_esc():
    lista(); vista("telnet://10.0.2.2:2426"); trova("Cambio operatore"); time.sleep(1)
    tocca("Utility"); trova("Ristampa"); time.sleep(1); tocca("Esc"); trova("Cambio operatore"); ok("Esc sullo schermo, server senza eco")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tasto(111); trova("Cambio operatore"); ok("Esc della tastiera, server senza eco")
    time.sleep(1); tocca("Utility"); trova("Ristampa"); time.sleep(1); tocca("Back", ultimo=True); trova("Cambio operatore"); ok("Indietro, server senza eco")
    time.sleep(1); tocca("Inventario"); trova("Giacenza"); time.sleep(1); tocca("F3"); trova("Cambio operatore"); ok("tasti funzione, server senza eco")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def ricevuto(quando):
    """Quello che il gestionale ha ricevuto: guardare le schermate non deve mandargli nulla."""
    print("..  %s: %s" % (quando, server("tail -n 12 /tmp/gestionale-2426.log | tr '\\n' ' '")), flush=True)


def prova_vista():
    lista(); vista("telnet://10.0.2.2:2426"); trova("Cambio operatore"); time.sleep(1)
    tocca("Magazzino", ultimo=True); trova("Sposta articolo"); time.sleep(1); foto("icone")
    tutto_schermo(); foto("tutto-schermo")
    assert not any("More actions" in t for t in testi()), "Le barre ci sono ancora"
    ok("tutto schermo, vista guidata")
    tocca("Exit full screen"); trova("More actions"); ok("uscita dal tutto schermo"); ricevuto("dopo uscita")
    lista(); tocca("Settings"); cerca("Guided, with buttons"); tocca("Guided, with buttons"); foto("scelta-vista"); tocca("Classic, terminal only"); time.sleep(1)
    lista(); tocca("Connected"); time.sleep(2); foto("classica"); ricevuto("classica")
    assert not any("Sposta articolo" == t for t in testi()), "I pulsanti ci sono ancora"
    ok("vista classica")
    tutto_schermo(); foto("classica-tutto-schermo"); ricevuto("a tutto schermo"); tocca("Exit full screen"); ricevuto("uscita")
    tocca("Guided view"); ricevuto("guidata"); trova("Sposta articolo"); ok("ritorno alla vista guidata")
    tocca("More actions"); tocca("Disconnect"); time.sleep(1)


def prova_magazzino():
    lista(); vista("telnet://10.0.2.2:2424"); trova("Cambio operatore"); time.sleep(1)
    a, b, c, d = limiti(cerca("Utility")); sh("shell", "input", "swipe", str(a + 9), str(b + 5), str(a + 9), str(b + 5), "900"); time.sleep(1)
    trova("Customize this entry"); scrivi("Attrezzi"); chiudi_tastiera(); tocca("Automatic", ultimo=True); tocca("Truck"); foto("personalizza"); tocca("Save", ultimo=True)
    cerca("Attrezzi"); foto("personalizzata"); ok("nome e icona scelti")
    scorri(su=False, volte=2); tocca("Inventario"); trova("Giacenza"); time.sleep(1); scrivi("8000000043030"); time.sleep(3)
    assert "QUANTITA 8000000043030" not in server("cat /tmp/gestionale-2424.log"), "L'invio automatico deve partire spento"
    ok("invio automatico spento di partenza")
    menu("Recent codes"); trova("8000000043030"); foto("ultimi-codici"); tocca("Cancel"); tocca("Back", ultimo=True); time.sleep(2)
    lista(); tocca("Settings"); cerca("Automatic Enter"); tocca("Automatic Enter"); cerca("Large buttons"); tocca("Large buttons"); time.sleep(1); foto("magazzino")
    lista(); foto("home-riprendi"); tocca("Connected"); trova("MAGAZZINO"); time.sleep(1); foto("pulsanti-grandi"); cerca("Inventario"); tocca("Inventario"); trova("Giacenza"); time.sleep(1); scrivi("8000000043030"); time.sleep(3)
    assert "QUANTITA 8000000043030" in server("cat /tmp/gestionale-2424.log"), "L'invio automatico non è partito"
    ok("invio automatico dopo la lettura")
    if sh("shell", "getprop", "ro.build.version.sdk").strip() == "26":
        # L'immagine di Android 8 per emulatore ha un difetto: la finestra del permesso fa cadere la sua barra di sistema.
        sh("shell", "pm", "grant", P, "android.permission.CAMERA")
    menu("Scan a code"); time.sleep(3); foto("fotocamera-permesso")
    for t in ("While using the app", "ALLOW", "Allow"):
        if any(t.lower() == x.lower() for x in testi()):
            tocca(t); break
    time.sleep(3)
    time.sleep(3)
    foto("fotocamera"); assert not sh("shell", "logcat", "-d", "-b", "crash").count("Process: com.marcosbox"), "BoxShell è caduta"; trova("Or use the device"); scrivi("5901234123457"); time.sleep(4)
    assert "ARTICOLO 5901234123457" in server("cat /tmp/gestionale-2424.log"), "Il codice letto non è arrivato"
    ok("schermata di lettura")
    lista(); tocca("Settings"); cerca("Automatic Enter"); tocca("Automatic Enter"); cerca("Large buttons"); tocca("Large buttons"); lista()


def prova_qr():
    import base64, json, zlib
    lista(); tocca("Settings"); cerca("Show QR"); tocca("Show QR"); trova("Which hosts?"); tocca("Show QR", ultimo=True); trova("BoxShell setup"); time.sleep(1); foto("qr"); tocca("Close", ultimo=True); ok("QR mostrato")
    z = zlib.compressobj(9, zlib.DEFLATED, -15)
    dati = json.dumps({"v": 1, "s": {"voci": "{}"}, "h": [{"id": "dal-qr", "protocol": "TELNET", "name": "Da QR", "host": "10.9.9.9", "guided": True, "postLogin": "cattivo"}]}).encode()
    link = "boxshell://config?d=" + base64.urlsafe_b64encode(z.compress(dati) + z.flush()).decode().rstrip("=")
    lista(); sh("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", "'%s'" % link); trova("Add these hosts?"); trova("10.9.9.9"); foto("qr-conferma")
    tocca("Add", ultimo=True); time.sleep(1); cerca("Da QR"); ok("configurazione aggiunta da QR, dopo conferma")


def prova_affiancate():
    """Come su un tablet: due sessioni nello stesso schermo, ognuna con la sua misura."""
    lista(); sh("shell", "wm", "size", "800x1280"); sh("shell", "wm", "density", "160"); time.sleep(4)
    try:
        lista(); foto("home-grande")
        for _ in range(2):
            lista(); cerca("Server"); esatto("Server"); time.sleep(6)
            chiudi_tastiera()
        menu("Two sessions"); time.sleep(2); foto("affiancate")
        chiudi_tastiera(); comando("riquadro-1", 30)
        sh("shell", "input", "tap", "150", "300"); time.sleep(2); comando("riquadro-2", 30); foto("affiancate-2")
        lista(); time.sleep(2); foto("home-anteprime"); trova("Open now")
        righe = [server("cat /tmp/boxshell-prova-riquadro-%d" % i) for i in (1, 2)]; print(righe)
        tocca("Settings"); cerca("Dark"); tocca("Dark"); tocca("Light"); time.sleep(3); lista(); foto("home-chiara"); tocca("Settings"); cerca("Light"); tocca("Light", ultimo=True); tocca("Dark"); time.sleep(3); lista()
        ok("due sessioni affiancate")
    finally:
        sh("shell", "wm", "size", "reset"); sh("shell", "wm", "density", "reset"); time.sleep(4)


def prova():
    """Se una parte non riesce si passa alla successiva: un solo giro mostra tutti i problemi."""
    prepara()
    errori = []
    solo = [x for x in os.environ.get("SOLO", "").split("|") if x]
    for titolo, f in PARTI:
        if solo and not any(x in titolo for x in solo):
            continue
        try:
            f()
        except (SystemExit, AssertionError, IndexError, ValueError) as e:
            foto("errore-" + f.__name__)
            print("..  gestionale: " + server("tail -n 25 /tmp/gestionale-2426.log | tr '\\n' ' '"), flush=True)
            errori.append(titolo)
            print("ERRORE  [%s] %s: %s" % (titolo, type(e).__name__, e), flush=True)
            server("pkill -CONT mosh-server")
            sh("shell", "am", "force-stop", P); lista()
    if errori:
        raise SystemExit("Parti non riuscite: " + ", ".join(errori))


PARTI = [
    ("esc", prova_esc),
    ("indietro", prova_indietro),
    ("rete", prova_rete),
    ("modulo dell'host: campi interi, gruppo, password", prova_1),
    ("ricerca", prova_2),
    ("file", prova_3),
    ("comandi con nome", prova_4),
    ("mosh", prova_5),
    ("scorciatoie", prova_6),
    ("shell locale", prova_locale),
    ("vista", prova_vista),
    ("suoni del magazzino", prova_7),
    ("magazzino", prova_magazzino),
    ("configurazione con QR", prova_qr),
    ("sessioni affiancate", prova_affiancate),
    ("backup: crea, cancella tutto, ripristina", prova_8),
    ("blocco", prova_9),
]

exec(src[fine_prova:])
