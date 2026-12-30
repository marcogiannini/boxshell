# Informativa sulla privacy di BoxShell

Ultimo aggiornamento: 30 dicembre 2026. [English below](#privacy-policy)

BoxShell è un client SSH e Telnet sviluppato da Marco Giannini. **Non raccoglie dati, non contiene pubblicità né strumenti di tracciamento e non invia nulla allo sviluppatore.**

## Dati salvati sul dispositivo

- Host, nomi utente, impostazioni, comandi rapidi e chiavi dei server accettati restano nella memoria privata dell'app.
- Password e chiavi private sono cifrate con una chiave custodita nel Keystore di Android.
- Se l'app si chiude per un errore, i dettagli tecnici restano sul dispositivo. Al riavvio puoi copiarli; non vengono inviati.
- Questi dati non entrano nei backup di Android. Se crei un backup dall'app, il file è cifrato con la tua password e viene salvato solo dove scegli tu.
- L'app non vede impronte né PIN: il controllo lo fa Android, che risponde soltanto se è riuscito.

## Dati inviati

L'app si collega solo ai server che scegli tu e invia loro ciò che serve al collegamento, come nome utente, password e testo digitato, e i file che scegli di caricare. Le connessioni SSH e Mosh sono cifrate. **Le connessioni Telnet non lo sono**: chi si trova sulla stessa rete può leggerne il contenuto.

## Autorizzazioni

- **Rete:** per collegarsi ai server.
- **Notifiche, servizio in primo piano e blocco dello stato di attività:** per tenere aperte le sessioni avviate da te mentre usi altre app.
- **Stato della rete e del Wi-Fi:** per mostrare se c'è linea e ricollegarsi quando torna. Non si leggono nome della rete né posizione.
- **Fotocamera:** solo mentre leggi un codice con l'app aperta su quella schermata. Le immagini si elaborano sul dispositivo e non vengono salvate né inviate.
- **Impronta e vibrazione:** per il blocco dell'app e gli avvisi, solo se li attivi.

## Eliminare i dati

Puoi eliminare host e chiavi dall'app. Disinstallandola si cancella tutto.

## Contatti

Per domande scrivi a info@marcosbox.com oppure apri una segnalazione su https://github.com/marcogiannini/boxshell/issues

---

# Privacy policy

Last updated: 30 December 2026.

BoxShell is an SSH and Telnet client developed by Marco Giannini. **It collects no data, contains no ads or trackers, and sends nothing to the developer.**

- **Stored on the device:** hosts, user names, settings, snippets and accepted server keys stay in the app's private storage. Passwords and private keys are encrypted with a key held in the Android Keystore. Crash details stay on the device and are never sent. None of this is included in Android backups. A backup you create in the app is encrypted with your password and saved only where you choose. Fingerprints and PINs are checked by Android; the app only learns whether the check succeeded.
- **Sent over the network:** the app connects only to the servers you choose and sends them what the connection needs, such as user name, password, typed text and the files you upload. SSH and Mosh connections are encrypted. **Telnet connections are not**: anyone on the same network can read them.
- **Permissions:** network, to reach your servers; network and Wi-Fi state, to show whether you are online and reconnect when the network is back (network name and location are not read); notifications, foreground service and wake lock, to keep the sessions you started open while you use other apps; camera, only while you scan a code, with images processed on the device and never saved or sent; fingerprint and vibration, for the app lock and alerts, only if you turn them on.
- **Deleting data:** delete hosts and keys in the app, or uninstall it to remove everything.
- **Contact:** info@marcosbox.com or https://github.com/marcogiannini/boxshell/issues
