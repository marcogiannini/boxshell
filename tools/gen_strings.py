#!/usr/bin/env python3
"""Genera gli strings.xml in italiano e inglese. Modificare qui, non i file XML."""
import os
from xml.sax.saxutils import escape

S = """
app_name|BoxShell|BoxShell
terminal|Terminale|Terminal
back|Indietro|Back
menu|Altre azioni|More actions
keyboard|Mostra la tastiera|Show keyboard
cancel|Annulla|Cancel
close|Chiudi|Close
ok|OK|OK
save|Salva|Save
add|Aggiungi|Add
edit|Modifica|Edit
delete|Elimina|Delete
copy|Copia|Copy
paste|Incolla|Paste
open|Apri|Open
copied|Copiato|Copied
copy_failed|Testo troppo lungo da copiare|Text is too long to copy
select_all|Seleziona tutto|Select all
open_link|Apri link|Open link
no_browser|Nessuna app può aprire il link|No app can open this link
clipboard_empty|Non c’è testo da incollare|There is no text to paste
search_hint|Cerca o scrivi utente@host|Search or type user@host
f_protocol|Protocollo|Protocol
p_local|Locale|Local
local_shell|Shell locale|Local shell
n_local|La shell di Android su questo dispositivo, senza rete. Ha solo i permessi di BoxShell: non è root e non vede i dati delle altre app.|The Android shell on this device, with no network. It only has BoxShell’s permissions: it is not root and cannot see other apps’ data.
telnet_warning|Telnet non è cifrato: chi è sulla stessa rete può leggere tutto, password comprese. Usalo solo su reti fidate e quando SSH non è disponibile.|Telnet is not encrypted: anyone on the same network can read everything, passwords included. Use it only on trusted networks and when SSH is not available.
closed_by_server|Il server ha chiuso il collegamento|The server closed the connection
err_jump_ssh|%1$s non usa SSH e non può fare da host ponte|%1$s does not use SSH and cannot be a jump host
guided_view|Vista guidata|Guided view
terminal_view|Mostra il terminale|Show the terminal
f_guided|Vista guidata|Guided view
n_guided|Mostra menu e richieste dei gestionali con pulsanti e campi. Quando non li riconosce resta il terminale.|Shows menus and prompts of text applications with buttons and fields. Anything else stays in the terminal.
automatic|Automatico|Automatic
f_back|Tasto per tornare indietro|Key to go back
back_ask|Con quale tasto si torna indietro?|Which key goes back?
f_menu_enter|Invio dopo la scelta dal menu|Enter after a menu choice
enter_auto|Solo se il programma lo aspetta|Only if the program waits for it
enter_always|Sempre|Always
enter_never|Mai|Never
enter|Invio|Enter
type_here|Scrivi o leggi un codice|Type or scan a code
hidden_typing|Scrivi: il testo non viene mostrato|Type: the text is not shown
app_theme|Tema dell’app|App theme
theme_dark|Scuro|Dark
theme_light|Chiaro|Light
theme_system|Come il sistema|Same as system
quick_format|Scrivi utente@host, utente@host:porta oppure telnet host|Type user@host, user@host:port or telnet host
connect|Collegati|Connect
connect_to|Collegati a %1$s|Connect to %1$s
disconnect|Disconnetti|Disconnect
reconnect|Ricollega|Reconnect
duplicate|Duplica|Duplicate
copy_of|%1$s (copia)|%1$s (copy)
open_now|Aperte ora|Open now
hosts|Host|Hosts
add_host|Aggiungi host|Add host
edit_host|Modifica host|Edit host
empty_title|Nessun host salvato|No saved hosts
empty_text|Aggiungi un server oppure scrivi utente@host qui sopra per collegarti subito.|Add a server, or type user@host above to connect right away.
nothing_found|Nessun host corrisponde a «%1$s».|No host matches “%1$s”.
delete_host_title|Eliminare %1$s?|Delete %1$s?
delete_host_text|Verranno eliminati anche la password e i tunnel salvati per questo host.|The password and tunnels saved for this host will be deleted too.
crash_title|L’app si è chiusa per un errore|The app closed because of an error
crash_text|I dettagli sono rimasti solo su questo telefono. Puoi copiarli per segnalare il problema.|The details are only on this phone. You can copy them to report the problem.
f_host|Host o indirizzo IP|Host or IP address
f_user|Utente|User
f_port|Porta|Port
f_name|Nome (facoltativo)|Name (optional)
color_n|Colore %1$d|Color %1$d
access|Accesso|Sign-in
f_key|Chiave SSH|SSH key
key_auto|Prova tutte le chiavi senza passphrase|Try all keys without a passphrase
key_none|Nessuna, usa la password|None, use the password
f_password|Password|Password
password_saved|Salvata: scrivi per cambiarla|Saved: type to change it
password_ask|Vuota: viene chiesta ogni volta|Empty: ask every time
forget_password|Dimentica la password salvata|Forget the saved password
session|Sessione|Session
f_post|Comandi da eseguire dopo l’accesso|Commands to run after sign-in
f_reconnect|Ricollega se cade la linea|Reconnect if the line drops
n_reconnect|Si ricollega appena torna la rete e ripete i comandi qui sopra. Nella vista guidata torna anche al menu in cui eri, senza reinviare codici o conferme.|Reconnects as soon as the network is back and runs the commands above again. In the guided view it also returns to the menu you were in, without resending codes or confirmations.
waiting_net|Rete assente. Mi ricollego appena torna.|No network. Reconnecting as soon as it is back.
net_paused|Rete assente. La sessione è ancora aperta.|No network. The session is still open.
resumed|Ricollegato: sei di nuovo dove eri.|Reconnected: you are back where you were.
back_nothing|Lo schermo non è cambiato. Se il tuo programma usa un altro tasto, tieni premuto «Indietro» per sceglierlo.|The screen did not change. If your program uses another key, press and hold “Back” to choose it.
net_title|Rete|Network
net_is|Rete: %1$s|Network: %1$s
net_none|assente|none
net_wifi|Wi-Fi|Wi-Fi
net_mobile|dati mobili|mobile data
net_other|collegata|connected
sig_3|segnale ottimo|strong signal
sig_2|segnale buono|good signal
sig_1|segnale debole|weak signal
sig_0|segnale molto debole|very weak signal
net_since|collegata dalle %1$s|connected since %1$s
net_recovered|Ricollegata da sola: %1$d|Reconnected on its own: %1$d
net_no_drops|Nessuna interruzione della rete da quando l’app è aperta.|No network interruptions since the app was opened.
net_drops|Interruzioni della rete:|Network interruptions:
net_ongoing|in corso|ongoing
f_compression|Compressione|Compression
n_compression|Utile solo con reti lente.|Only useful on slow networks.
f_agent|Inoltra le chiavi al server|Forward keys to the server
n_agent|Chi amministra il server può usarle finché sei collegato. Attivalo solo se ti fidi.|Whoever runs the server can use them while you are connected. Turn on only if you trust it.
network|Rete|Network
f_jump|Passa da un host ponte|Go through a jump host
jump_none|No, collegamento diretto|No, connect directly
tunnels|Tunnel|Tunnels
add_tunnel|Aggiungi tunnel|Add tunnel
t_local|Locale: una porta del telefono arriva a un servizio del server|Local: a phone port reaches a service on the server
t_remote|Remoto: una porta del server arriva a un servizio del telefono|Remote: a server port reaches a service on the phone
t_dynamic|Dinamico: proxy SOCKS5 sul telefono|Dynamic: SOCKS5 proxy on the phone
t_listen_phone|Porta sul telefono|Port on the phone
t_listen_server|Porta sul server|Port on the server
t_dest_server|Destinazione vista dal server|Destination as seen from the server
t_dest_phone|Destinazione vista dal telefono|Destination as seen from the phone
t_dest_port|Porta di destinazione|Destination port
f_only_tunnels|Apri solo i tunnel|Open tunnels only
n_only_tunnels|Si collega senza avviare una shell.|Connects without starting a shell.
tunnels_active|Tunnel attivi:\\n%1$s|Active tunnels:\\n%1$s
tunnel_failed|Tunnel %1$s non aperto: %2$s|Tunnel %1$s not opened: %2$s
e_host|Scrivi un host o un indirizzo IP|Enter a host or IP address
e_user|Scrivi il nome utente|Enter the user name
e_port|Scrivi una porta da 1 a 65535|Enter a port from 1 to 65535
e_port_range|Scrivi una porta da %1$d a 65535|Enter a port from %1$d to 65535
e_no_tunnel|Aggiungi almeno un tunnel|Add at least one tunnel
save_failed|Salvataggio non riuscito|Could not save
keys|Chiavi SSH|SSH keys
generate|Genera chiave|Generate key
import_key|Importa chiave|Import key
no_keys_title|Nessuna chiave|No keys
no_keys_text|Con una chiave entri senza password. Generane una, poi incolla la parte pubblica nel file ~/.ssh/authorized_keys del server.|A key lets you sign in without a password. Generate one, then paste the public part into ~/.ssh/authorized_keys on the server.
with_passphrase|con passphrase|with passphrase
copy_public|Copia chiave pubblica|Copy public key
share_public|Condividi chiave pubblica|Share public key
delete_key_title|Eliminare la chiave %1$s?|Delete key %1$s?
delete_key_text|La parte privata esiste solo su questo telefono e non si potrà recuperare. Controlla di avere un altro modo per entrare nei server che la usano.|The private part exists only on this phone and cannot be recovered. Make sure you have another way into the servers that use it.
key_default_name|telefono|phone
key_imported_name|importata|imported
key_format_note|La chiave pubblica è nel formato OpenSSH, quello di Linux, macOS e Windows. Quella privata resta cifrata sul telefono.|The public key uses the OpenSSH format, as on Linux, macOS and Windows. The private key stays encrypted on the phone.
import_formats|Puoi importare chiavi private OpenSSH, PEM e PuTTY (.ppk).|You can import OpenSSH, PEM and PuTTY (.ppk) private keys.
key_name|Nome|Name
key_type|Tipo|Type
passphrase_optional|Passphrase (facoltativa)|Passphrase (optional)
passphrase_again|Ripeti la passphrase|Repeat the passphrase
passphrase_needed|Questa chiave è protetta: scrivi la passphrase|This key is protected: enter the passphrase
passphrase_wrong|Passphrase errata, riprova|Wrong passphrase, try again
e_name|Scrivi un nome|Enter a name
e_match|Le due passphrase sono diverse|The passphrases do not match
generating|Generazione della chiave…|Generating key…
checking|Controllo della chiave…|Checking key…
from_file|Da un file|From a file
from_clipboard|Dagli appunti|From the clipboard
no_picker|Nessuna app per scegliere i file|No app available to pick files
too_big|Il file è troppo grande per essere una chiave|The file is too large to be a key
import_failed|Chiave non importata|Key not imported
import_failed_text|Serve una chiave privata in formato OpenSSH, PEM o PuTTY. Dettaglio: %1$s|A private key in OpenSSH, PEM or PuTTY format is needed. Detail: %1$s
commands|Comandi|Commands
keys_short|Chiavi|Keys
all_groups|Tutti|All
resume|Riprendi|Resume
last_used|Ultimo usato|Last used
snippet_fields|Metti fra graffe quello che cambia, per esempio «systemctl restart {servizio}»: l’app lo chiede prima di eseguire.|Put what changes in braces, for example “systemctl restart {service}”: the app asks for it before running.
snippet_run|Completa il comando|Fill in the command
run|Esegui|Run
warehouse|Magazzino|Warehouse
s_auto_enter|Invio automatico dopo la lettura|Automatic Enter after a scan
n_auto_enter|Conferma da solo i codici letti. Lascialo spento se a volte li completi a mano.|Confirms scanned codes by itself. Leave it off if you sometimes finish them by hand.
s_big|Pulsanti grandi|Large buttons
n_big|Pulsanti e testi più grandi nella vista guidata, comodi con i guanti.|Larger buttons and text in guided view, easier with gloves.
qr_section|Configura altri dispositivi|Set up other devices
qr_note|Passa host e impostazioni con un codice QR. Password, chiavi e tunnel non vengono inclusi.|Share hosts and settings with a QR code. Passwords, keys and tunnels are not included.
qr_show|Mostra QR|Show QR
qr_read|Leggi QR|Read QR
qr_choose|Quali host?|Which hosts?
qr_config|Configurazione BoxShell|BoxShell setup
qr_hint|Sull’altro dispositivo apri Impostazioni e tocca Leggi QR.|On the other device, open Settings and tap Read QR.
qr_too_big|Troppi host per un solo QR: scegline meno e ripeti con gli altri.|Too many hosts for one QR: choose fewer and repeat with the others.
qr_not|Questo codice non contiene una configurazione di BoxShell.|This code does not hold a BoxShell setup.
qr_add|Aggiungere questi host?|Add these hosts?
qr_add_note|Continua solo se il QR viene da una persona di cui ti fidi. Le password andranno inserite al primo collegamento.|Continue only if the QR comes from someone you trust. You will enter passwords on the first connection.
qr_add_ok|Aggiungi|Add
qr_done|Configurazione aggiunta|Setup added
scan_code|Leggi un codice|Scan a code
scan_reader|Oppure usa il lettore del dispositivo|Or use the device’s scanner
scan_light|Luce|Light
scan_denied|Senza il permesso della fotocamera non si possono leggere codici. Puoi concederlo nelle impostazioni di Android.|Codes cannot be read without camera permission. You can grant it in Android settings.
scan_none|Fotocamera non disponibile|Camera not available
recent_codes|Ultimi codici|Recent codes
save_text|Salva il testo in un file|Save text to a file
saved_text|Testo salvato|Text saved
split_on|Affianca due sessioni|Two sessions side by side
split_off|Una sessione sola|Single session
entry_edit|Personalizza la voce|Customize this entry
entry_name|Nome|Name
entry_icon|Icona|Icon
settings|Impostazioni|Settings
appearance|Aspetto del terminale|Terminal appearance
text_size|Dimensione del testo: %1$s|Text size: %1$s
text_size_label|Dimensione del testo|Text size
behavior|Comportamento|Behavior
s_awake|Mantieni attive le sessioni a schermo spento|Keep sessions alive with the screen off
n_awake|Consuma più batteria mentre sei collegato.|Uses more battery while you are connected.
s_screen|Lascia acceso lo schermo nel terminale|Keep the screen on in the terminal
s_bell|Vibra al segnale acustico|Vibrate on terminal bell
s_backspace|Backspace invia Ctrl+H|Backspace sends Ctrl+H
n_backspace|Attivalo se su un server Backspace non cancella.|Turn on if Backspace does not delete on a server.
snippets|Comandi rapidi|Snippets
snippets_note|Si eseguono subito dal menu del terminale.|They run right away from the terminal menu.
add_snippet|Aggiungi comando|Add snippet
no_snippets|Aggiungi prima un comando rapido|Add a snippet first
known_hosts|Chiavi dei server|Server keys
known_note|I server che hai accettato. Se una chiave cambia, BoxShell blocca il collegamento e ti avvisa.|The servers you accepted. If a key changes, BoxShell stops the connection and warns you.
known_empty|Nessun server accettato finora.|No servers accepted yet.
forget_key_title|Dimenticare la chiave di %1$s?|Forget the key of %1$s?
forget_key_text|Al prossimo collegamento dovrai verificarla di nuovo.|You will have to check it again next time you connect.
support|Sostieni il progetto|Support the project
support_note|BoxShell è gratuita e senza pubblicità. Se ti è utile, puoi offrirmi un caffè.|BoxShell is free and has no ads. If you find it useful, you can buy me a coffee.
support_button|Dona su Ko-fi|Donate on Ko-fi
privacy_policy|Informativa sulla privacy|Privacy policy
about|Informazioni|About
about_text|BoxShell %1$s, creata da Marco Giannini di Marco’s Box. Licenza MIT.\\n\\nConnessioni SSH con JSch (mwiede) e Bouncy Castle. Nessun dato raccolto: l’app si collega solo ai tuoi server.|BoxShell %1$s, created by Marco Giannini of Marco’s Box. MIT License.\\n\\nSSH connections by JSch (mwiede) and Bouncy Castle. No data collected: the app only talks to your servers.
about_blog|Visita il blog: marcosbox.com|Visit the blog: marcosbox.com
about_mail|Scrivi a info@marcosbox.com|Write to info@marcosbox.com
about_no_app|Nessuna app disponibile: indirizzo copiato|No app available: address copied
f_group|Gruppo (facoltativo)|Group (optional)
n_mosh|Resta collegato quando cambi rete o il segnale va e viene. Sul server deve esserci mosh e servono le porte UDP 60000–61000 aperte.|Stays connected when you change network or the signal comes and goes. The server needs mosh installed and UDP ports 60000–61000 open.
f_auto|Collegati all’avvio|Connect on startup
n_auto|Aprendo BoxShell si parte subito da questo host.|BoxShell opens straight to this host.
err_jump_mosh|Mosh non può passare attraverso un host ponte|Mosh cannot go through a jump host
err_mosh|Mosh non è partito. Controlla che sul server sia installato. Risposta: %1$s|Mosh did not start. Check that it is installed on the server. Reply: %1$s
mosh_silent|Il server non risponde: riprendo appena torna la rete|No reply from the server: it will resume when the network is back
search|Cerca|Search
search_text|Cerca nel terminale|Search the terminal
search_none|Nessuno|None
search_up|Risultato precedente|Previous match
search_down|Risultato successivo|Next match
snippet_name|Nome (facoltativo)|Name (optional)
snippet_text|Comando|Command
snippet_where|Dove compare|Where it appears
snippet_all|In tutti gli host|On all hosts
snippet_only|Solo su %1$s|Only on %1$s
e_snippet|Scrivi il comando|Enter the command
s_fullscreen|Terminale a tutto schermo|Full screen terminal
n_fullscreen|Nasconde barre di Android, schede e tasti. Si attiva anche dal menu del terminale.|Hides the Android bars, tabs and keys. Also available from the terminal menu.
full_enter|Tutto schermo|Full screen
full_exit|Esci da tutto schermo|Exit full screen
full_hint|Per uscire tocca il pulsante in alto a destra|To exit, tap the button at the top right
s_view|Vista dei gestionali|View for text applications
view_guided|Guidata, con pulsanti|Guided, with buttons
view_classic|Classica, solo terminale|Classic, terminal only
n_view|La vista classica vale per tutti gli host.|The classic view applies to all hosts.
s_sounds|Suoni nella vista guidata|Sounds in guided view
n_sounds|Dopo ogni invio un suono e una vibrazione dicono se è andata bene o se c’è un errore.|After each entry, a sound and a vibration tell whether it worked or there was an error.
security|Sicurezza|Security
s_lock|Blocca con impronta o PIN|Lock with fingerprint or PIN
n_lock|Si richiude dopo 30 secondi fuori dall’app. Le sessioni aperte restano attive.|Locks after 30 seconds outside the app. Open sessions stay active.
lock_unavailable|Imposta prima un blocco schermo sul telefono|Set a screen lock on the phone first
s_hide|Nascondi lo schermo nelle app recenti|Hide the screen in recent apps
n_hide_old|Su questa versione di Android impedisce anche di fare schermate.|On this version of Android it also blocks screenshots.
locked|BoxShell è bloccata|BoxShell is locked
unlock|Sblocca|Unlock
unlock_why|Conferma che sei tu|Confirm it’s you
backup|Backup|Backup
backup_note|Un solo file con host, password, chiavi, comandi e impostazioni, protetto da una password.|A single file with hosts, passwords, keys, commands and settings, protected by a password.
backup_create|Crea backup|Create backup
backup_restore|Ripristina backup|Restore backup
backup_password|Password del backup|Backup password
backup_again|Ripeti la password|Repeat the password
backup_wrong|Password errata, riprova|Wrong password, try again
backup_warning|Scegli una password lunga e non perderla: senza, il file non si può aprire in nessun modo.|Choose a long password and do not lose it: without it, the file cannot be opened in any way.
backup_merge|Gli host e le chiavi del backup si aggiungono a quelli già presenti.|Hosts and keys from the backup are added to the ones already here.
backup_done|Backup creato|Backup created
backup_done_text|Conservalo fuori dal telefono, per esempio sul computer. Contiene le chiavi dei tuoi server: chi ha file e password può entrare.|Keep it outside the phone, for example on your computer. It holds the keys to your servers: anyone with the file and the password can get in.
backup_restored|Backup ripristinato|Backup restored
backup_restored_text|Host: %1$d\\nChiavi: %2$d|Hosts: %1$d\\nKeys: %2$d
backup_failed|Backup non riuscito|Backup failed
backup_not|Questo file non è un backup di BoxShell|This file is not a BoxShell backup
backup_retry|Ripeti il backup|Try the backup again
e_backup_short|Almeno 8 caratteri|At least 8 characters
e_backup_match|Le due password sono diverse|The passwords do not match
continue_|Continua|Continue
please_wait|Un momento…|One moment…
files|File del server|Server files
upload|Carica|Upload
download|Scarica|Download
new_folder|Nuova cartella|New folder
parent_folder|Cartella superiore|Parent folder
empty_folder|Cartella vuota|Empty folder
too_many_files|Mostro i primi %1$d di %2$d.|Showing the first %1$d of %2$d.
rename|Rinomina|Rename
copy_path|Copia percorso|Copy path
bad_name|Nome non valido|Invalid name
delete_file_title|Eliminare %1$s?|Delete %1$s?
delete_file_text|Il file sparisce dal server e non si può recuperare.|The file is removed from the server and cannot be recovered.
delete_folder_text|Si può eliminare solo se è vuota.|It can only be deleted if it is empty.
downloading|Scarico %1$s|Downloading %1$s
downloaded|Scaricato|Downloaded
uploading|Carico %1$s|Uploading %1$s
uploading_n|Carico %1$d file|Uploading %1$d files
uploaded|Caricato|Uploaded
overwrite_title|Esistono già. Sostituirli?|They already exist. Replace them?
overwrite|Sostituisci|Replace
retry|Riprova|Try again
sftp_failed|Operazione non riuscita|Operation failed
sftp_denied|Il server non te lo permette: servono altri permessi.|The server does not allow it: other permissions are needed.
sftp_missing|Il file o la cartella non esiste più.|The file or folder no longer exists.
sftp_closed|Il collegamento SSH è caduto: torna al terminale e ricollegati.|The SSH connection was lost: go back to the terminal and reconnect.
st_connected|Collegato|Connected
st_connecting|Collegamento in corso|Connecting
st_closed|Chiusa|Closed
st_asking|In attesa di una risposta|Waiting for your answer
connecting_to|Collegamento a %1$s…|Connecting to %1$s…
cancelled|Collegamento annullato|Connection cancelled
connection_lost|Connessione caduta|Connection lost
retry_in|%1$s. Nuovo tentativo tra %2$d s|%1$s. Trying again in %2$d s
exit_code|Sessione terminata con codice %1$d|Session ended with code %1$d
not_accepted|Non accettata, riprova.|Not accepted, try again.
password_for|Password di %1$s|Password for %1$s
passphrase_for|Passphrase della chiave %1$s|Passphrase for key %1$s
server_asks|Il server chiede|The server asks
key_new_title|Primo collegamento a questo server|First connection to this server
key_new_text|Confronta l’impronta di %1$s con quella fornita da chi gestisce il server.|Compare the fingerprint of %1$s with the one given by the server’s administrator.
key_trust|Accetta e collegati|Accept and connect
key_changed_title|La chiave del server è cambiata|The server key has changed
key_changed_text|%1$s non è più riconoscibile. Può essere stato reinstallato, oppure qualcuno sta intercettando il collegamento. Continua solo se sai perché è cambiata.|%1$s can no longer be recognized. It may have been reinstalled, or someone may be intercepting the connection. Continue only if you know why it changed.
key_old|Impronta salvata|Saved fingerprint
key_replace|Sostituisci chiave|Replace key
err_unknown_host|Host non trovato: controlla il nome e la connessione a Internet|Host not found: check the name and your internet connection
err_refused|Connessione rifiutata: controlla la porta e che il servizio SSH sia attivo|Connection refused: check the port and that the SSH service is running
err_timeout|Il server non risponde|The server is not responding
err_unreachable|Rete non raggiungibile|Network unreachable
err_auth|Accesso negato: controlla utente, password o chiave|Access denied: check user, password or key
err_algorithms|Il server usa solo algoritmi vecchi e non sicuri|The server only offers old, insecure algorithms
err_generic|Collegamento non riuscito: %1$s|Could not connect: %1$s
show_function_keys|Mostra tasti F1–F12 e simboli|Show F1–F12 and symbols
hide_function_keys|Nascondi tasti F1–F12 e simboli|Hide F1–F12 and symbols
show_keys|Mostra barra dei tasti|Show key bar
hide_keys|Nascondi barra dei tasti|Hide key bar
clear_history|Cancella cronologia|Clear scrollback
paste_lines_title|Incollare più righe?|Paste several lines?
paste_lines_text|Il testo ha %1$d righe: la shell le eseguirà una dopo l’altra.|The text has %1$d lines: the shell will run them one after another.
up|Su|Up
down|Giù|Down
left|Sinistra|Left
right|Destra|Right
channel_sessions|Sessioni aperte|Open sessions
needs_answer|%1$s aspetta una risposta|%1$s needs your answer
close_all|Chiudi tutte|Close all
"""
P = {"open_sessions": (("%d sessione aperta", "%d sessioni aperte"), ("%d open session", "%d open sessions"))}

here = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
rows = [l.split("|") for l in S.strip().splitlines()]
# «c("|")» e simili non passano da qui: ogni riga deve avere esattamente tre campi.
assert all(len(r) == 3 for r in rows), [r for r in rows if len(r) != 3]
for d, i in (("values", 2), ("values-it", 1)):
    os.makedirs(os.path.join(here, d), exist_ok=True)
    with open(os.path.join(here, d, "strings.xml"), "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generato da tools/gen_strings.py -->\n<resources>\n')
        for r in rows:
            f.write('    <string name="%s">%s</string>\n' % (r[0], escape(r[i]).replace("\\\\n", "\\n").replace("'", "\\'")))
        for k, v in P.items():
            one, other = v[0 if d == "values-it" else 1]
            many = '        <item quantity="many">%s</item>\n' % other if d == "values-it" else ""
            f.write('    <plurals name="%s">\n        <item quantity="one">%s</item>\n%s        <item quantity="other">%s</item>\n    </plurals>\n' % (k, one, many, other))
        f.write("</resources>\n")
