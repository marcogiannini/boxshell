# Scheda di BoxShell sul Google Play Store

## Italiano

**Nome dell'app** (29/30)

BoxShell: client SSH e Telnet

**Descrizione breve** (65/80)

Terminale SSH e Telnet veloce, con schede, tunnel e vista guidata

**Descrizione completa**

```
BoxShell è un client SSH e Telnet leggero e veloce, senza pubblicità e senza raccolta di dati.

TERMINALE
• 256 colori e truecolor, 10.000 righe di cronologia con ricerca, sei temi
• Più sessioni in schede, che restano aperte in background
• Riconnessione appena torna la rete, con ritorno al menu in cui eri
• Icona della rete sempre in vista, con le ultime interruzioni
• Barra con Esc, Tab, Ctrl, Alt e frecce; zoom con due dita e selezione del testo
• Shell locale di Android, senza rete e senza root

VISTA GUIDATA
• I menu dei gestionali a caratteri diventano pulsanti e campi
• Tasti fisici e lettori di codici a barre continuano a funzionare
• Suono e vibrazione dopo ogni invio, se li vuoi
• Pulsanti grandi, nomi e icone personalizzabili, ultimi codici letti
• Lettura dei codici con la fotocamera e invio automatico, a scelta

SSH
• Chiavi Ed25519, ECDSA e RSA, generate sul dispositivo o importate
• File del server via SFTP: scarica, carica, rinomina, elimina
• Mosh, per restare collegati quando il segnale va e viene
• Tunnel locali, remoti e SOCKS5, collegamento attraverso un host ponte
• Avviso se la chiave di un server cambia

SICUREZZA
• Password e chiavi private cifrate con il Keystore di Android
• Blocco con impronta o PIN
• Backup di host e chiavi in un file protetto da password
• Configurazione di altri dispositivi con un QR, senza password dentro
• Nessun account, nessun tracciamento
• Codice aperto, licenza MIT

Telnet non è una connessione cifrata: usalo solo su reti fidate.
```

## English

**Nome dell'app** (29/30)

BoxShell: SSH & Telnet client

**Descrizione breve** (65/80)

Fast SSH and Telnet terminal with tabs, tunnels and a guided view

**Descrizione completa**

```
BoxShell is a fast, lightweight SSH and Telnet client with no ads and no data collection.

TERMINAL
• 256 colors and truecolor, 10,000 lines of searchable scrollback, six themes
• Several sessions in tabs, kept open in the background
• Reconnects as soon as the network is back and returns to the menu you were in
• Network icon always visible, with recent interruptions
• Key bar with Esc, Tab, Ctrl, Alt and arrows; pinch zoom and text selection
• Local Android shell, with no network and no root

GUIDED VIEW
• Menus of text-based business applications become buttons and fields
• Hardware keys and barcode scanners keep working
• Optional sound and vibration after each entry
• Large buttons, custom names and icons, recent codes
• Camera scanning and automatic Enter, if you want them

SSH
• Ed25519, ECDSA and RSA keys, generated on the device or imported
• Server files over SFTP: download, upload, rename, delete
• Mosh, to stay connected when the signal comes and goes
• Local, remote and SOCKS5 tunnels, jump host
• Warning when a server key changes

SECURITY
• Passwords and private keys encrypted with the Android Keystore
• Lock with fingerprint or PIN
• Backup of hosts and keys in a password-protected file
• Set up other devices with a QR code, with no passwords in it
• No account, no tracking
• Open source, MIT license

Telnet connections are not encrypted: use them only on trusted networks.
```

## Servizio in primo piano (specialUse)

Testo per la dichiarazione, in inglese perché lo legge il revisore:

> BoxShell is an SSH/Telnet client. When the user opens a connection, a foreground service keeps that interactive terminal session and its tunnels alive while the user switches to another app or turns the screen off. The session lasts until the user closes it, with no predictable end, so other foreground service types do not fit. A persistent notification shows the open sessions and has a "Close all" action. The service stops as soon as the last session is closed. If it were interrupted, remote commands would be cut off and unsaved work lost.
