# BoxShell

Client SSH e Telnet per Android: veloce, leggero, con interfaccia grafica in italiano e inglese.
Si ispira alle funzioni di [ConnectBot](https://github.com/connectbot/connectbot), ma il codice è nuovo.

[English](README.en.md)

## Cosa fa

- **Host salvati** con nome e colore, ricerca e collegamento rapido scrivendo `utente@host:porta`.
- **Più sessioni** in schede, che restano aperte in background e si ricollegano se cade la linea.
- **Terminale** xterm a 256 colori e truecolor, 10.000 righe di cronologia, sei temi, zoom con due dita, selezione con maniglie, link, mouse nei programmi che lo usano.
- **Barra dei tasti** con Esc, Tab, Ctrl, Alt e frecce; F1–F12 e simboli dal menu.
- **Chiavi** Ed25519, ECDSA e RSA: si generano sul telefono o si importano (OpenSSH, PEM, PuTTY).
- **Vista guidata** per i gestionali a caratteri: menu, richieste e tasti funzione diventano pulsanti e campi. Tasti fisici e lettori di codici a barre continuano a funzionare.
- **Tunnel** locali, remoti e dinamici (SOCKS5), collegamento attraverso un host ponte.
- **Comandi rapidi** e comandi da eseguire dopo l'accesso.

- **Telnet** per router, switch e apparati che non hanno SSH: `telnet host` o `telnet host porta`. Non è cifrato, l'app lo ricorda.

Non ci sono, per ora: Mosh, shell locale e trasferimento di file.

## Sicurezza

- Password e chiavi private sono cifrate con una chiave AES che resta nel Keystore di Android.
- La chiave di ogni server va accettata al primo collegamento; se cambia, il collegamento si ferma.
- Nessun dato raccolto: l'app si collega solo ai tuoi server.

## Perché è veloce

- Ogni cella dello schermo sta in due matrici di numeri: nessun oggetto da creare per ogni carattere.
- Il testo semplice viene copiato a blocchi e le righe uscite dalla cronologia vengono riutilizzate.
- I dati si elaborano sul thread di rete; lo schermo si ridisegna al massimo una volta per fotogramma.
- Interfaccia con le viste native di Android, senza librerie grafiche: l'APK pesa circa mezzo megabyte.

## Compilare

La build gira su GitHub Actions a ogni push su `main`. In locale: `./gradlew assembleGithubRelease`.

I testi dell'app si modificano in `tools/gen_strings.py`, non negli `strings.xml`.

La variante `play` è quella per il Google Play Store, senza link per le donazioni: `./gradlew bundlePlayRelease`. I testi della scheda sono in `play-store/`.

### Firma dell'APK

Nei segreti del repository servono `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` e `ANDROID_KEY_PASSWORD`. Senza, l'APK viene firmato con la chiave di debug e la release non viene pubblicata.

### Nuova versione

Aggiorna `versionName` e `versionCode` in `app/build.gradle.kts` e aggiungi `.github/release-notes/vX.Y.Z.md`.

## Sostieni il progetto

BoxShell è gratuita, open source e senza pubblicità. Se ti è utile, puoi offrirmi un caffè su Ko-fi.

[![Sostienimi su Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/marcosbox)

## Licenza

MIT. Usa [JSch](https://github.com/mwiede/jsch) (BSD) e [Bouncy Castle](https://www.bouncycastle.org) (MIT).
