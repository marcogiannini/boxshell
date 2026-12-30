# BoxShell

Client SSH e Telnet per Android: veloce, leggero, con interfaccia grafica in italiano e inglese.
Si ispira alle funzioni di [ConnectBot](https://github.com/connectbot/connectbot), ma il codice è nuovo.

[English](README.en.md)

## Cosa fa

- **Host salvati** con nome, colore e gruppo, ricerca e collegamento rapido scrivendo `utente@host:porta`. Tenendo premuta l'icona dell'app compaiono gli ultimi usati, e un host può partire da solo all'avvio. La home mostra in anteprima le sessioni aperte; sugli schermi piccoli un pulsante riprende l'ultima.
- **Più sessioni** in schede, che restano aperte in background e si ricollegano appena torna la rete. Nella vista guidata si torna anche al menu in cui si era. L'icona della rete è sempre in vista e mostra le interruzioni.
- **Terminale** xterm a 256 colori e truecolor, 10.000 righe di cronologia con ricerca, sei temi, tutto schermo, zoom con due dita, selezione con maniglie, link, mouse nei programmi che lo usano.
- **Barra dei tasti** con Esc, Tab, Ctrl, Alt e frecce; F1–F12 e simboli dal menu.
- **Chiavi** Ed25519, ECDSA e RSA: si generano sul telefono o si importano nei formati OpenSSH, PEM e PuTTY (`.ppk` versione 2 e 3), anche con passphrase.
- **File del server** via SFTP: sfoglia, scarica, carica, rinomina ed elimina, sulla connessione già aperta.
- **Mosh**, per restare collegati quando il segnale va e viene o si passa dal Wi-Fi alla rete mobile.
- **Vista guidata** per i gestionali a caratteri: menu, richieste e tasti funzione diventano pulsanti e campi, con un pulsante per tornare al menu precedente. Chi preferisce il terminale puro sceglie la vista classica nelle impostazioni. Tasti fisici e lettori di codici a barre continuano a funzionare. A scelta, un suono e una vibrazione dicono dopo ogni invio se è andata bene. Per il magazzino ci sono anche pulsanti grandi, nomi e icone personalizzabili, ultimi codici letti, lettura con la fotocamera e, a scelta, l'invio automatico dopo ogni lettura.
- **Tunnel** locali, remoti e dinamici (SOCKS5), collegamento attraverso un host ponte.
- **Comandi rapidi** con un nome, per tutti gli host o per uno solo, con parti da completare al momento (`systemctl restart {servizio}`), e comandi da eseguire dopo l'accesso.
- **Backup** di host, password, chiavi, comandi e impostazioni in un file protetto da password.
- **Telnet** per router, switch e apparati che non hanno SSH: `telnet host` o `telnet host porta`. Non è cifrato, l'app lo ricorda.
- **Configurazione con QR**: un dispositivo mostra il codice, gli altri lo leggono. Password, chiavi e tunnel non vengono inclusi.
- **Due sessioni affiancate** sui tablet e testo della sessione salvabile in un file.
- **Shell locale**: la shell di Android sul dispositivo, senza rete e senza root.

Il **Protocollo** di ogni host si sceglie fra SSH, Mosh, Telnet e Locale.

### Mosh

Si sceglie come protocollo dell'host. Sul server serve il pacchetto `mosh` e vanno aperte le porte UDP 60000–61000. L'accesso avviene sempre via SSH, poi il terminale passa su UDP. Mosh trasmette solo lo schermo: la cronologia non si può scorrere, e non si può usare insieme a un host ponte.

## Sicurezza

- Password e chiavi private sono cifrate con una chiave AES che resta nel Keystore di Android.
- La chiave di ogni server va accettata al primo collegamento; se cambia, il collegamento si ferma.
- L'app si può bloccare con impronta o PIN e nascondere nell'elenco delle app recenti.
- Il backup è cifrato con AES-256-GCM e una chiave ricavata dalla password con PBKDF2 (600.000 passaggi). Senza password non si può aprire.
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

## Sostieni il progetto

BoxShell è gratuita, open source e senza pubblicità. Se ti è utile, puoi offrirmi un caffè su Ko-fi.

[![Sostienimi su Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/marcosbox)

## Licenza

MIT. Usa [JSch](https://github.com/mwiede/jsch) (BSD) e [Bouncy Castle](https://www.bouncycastle.org) (MIT).
