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
• 256 colori e truecolor, 10.000 righe di cronologia, sei temi
• Più sessioni in schede, che restano aperte in background
• Riconnessione automatica se cade la linea
• Barra con Esc, Tab, Ctrl, Alt e frecce; zoom con due dita e selezione del testo

VISTA GUIDATA
• I menu dei gestionali a caratteri diventano pulsanti e campi
• Tasti fisici e lettori di codici a barre continuano a funzionare

SSH
• Chiavi Ed25519, ECDSA e RSA, generate sul dispositivo o importate
• Tunnel locali, remoti e SOCKS5, collegamento attraverso un host ponte
• Avviso se la chiave di un server cambia

SICUREZZA
• Password e chiavi private cifrate con il Keystore di Android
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
• 256 colors and truecolor, 10,000 lines of scrollback, six themes
• Several sessions in tabs, kept open in the background
• Automatic reconnection if the line drops
• Key bar with Esc, Tab, Ctrl, Alt and arrows; pinch zoom and text selection

GUIDED VIEW
• Menus of text-based business applications become buttons and fields
• Hardware keys and barcode scanners keep working

SSH
• Ed25519, ECDSA and RSA keys, generated on the device or imported
• Local, remote and SOCKS5 tunnels, jump host
• Warning when a server key changes

SECURITY
• Passwords and private keys encrypted with the Android Keystore
• No account, no tracking
• Open source, MIT license

Telnet connections are not encrypted: use them only on trusted networks.
```

## Servizio in primo piano (specialUse)

Testo per la dichiarazione, in inglese perché lo legge il revisore:

> BoxShell is an SSH/Telnet client. When the user opens a connection, a foreground service keeps that interactive terminal session and its tunnels alive while the user switches to another app or turns the screen off. The session lasts until the user closes it, with no predictable end, so other foreground service types do not fit. A persistent notification shows the open sessions and has a "Close all" action. The service stops as soon as the last session is closed. If it were interrupted, remote commands would be cut off and unsaved work lost.
