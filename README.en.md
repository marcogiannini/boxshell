# BoxShell

A fast, lightweight SSH and Telnet client for Android, in Italian and English.
Inspired by the features of [ConnectBot](https://github.com/connectbot/connectbot), written from scratch.

[Italiano](README.md)

- Saved hosts with names, colors and groups, search, quick connect by typing `user@host:port`. Long-press the app icon for the latest ones, or let one host open on startup. The home screen previews open sessions.
- Several sessions in tabs, kept alive in the background, with automatic reconnection.
- xterm terminal with 256 colors and truecolor, 10,000 lines of searchable scrollback, full screen, six themes, pinch zoom, text selection, links, mouse support.
- Key bar with Esc, Tab, Ctrl, Alt and arrows; F1–F12 and symbols from the menu.
- Ed25519, ECDSA and RSA keys, generated on the phone or imported in OpenSSH, PEM and PuTTY (`.ppk` version 2 and 3) format, with or without a passphrase.
- Server files over SFTP: browse, download, upload, rename and delete on the connection already open.
- Mosh, to stay connected when the signal comes and goes or you move from Wi-Fi to mobile data.
- Guided view for text-based business applications: menus, prompts and function keys become buttons and fields. Prefer the plain terminal? Pick the classic view in the settings. Hardware keys and barcode scanners keep working. Optionally, a sound and a vibration tell whether each entry worked.
- Local, remote and dynamic (SOCKS5) tunnels, jump host.
- Named snippets, for all hosts or just one, with parts to fill in (`systemctl restart {service}`), and commands to run after sign-in.
- Set up other devices with a QR code; passwords, keys and tunnels are never included.
- For warehouses: large buttons, custom entry names and icons, recent codes, camera scanning and optional automatic Enter after each scan.
- Two sessions side by side on tablets, and session text saved to a file.
- Automatic reconnection as soon as the network is back; the guided view also returns to the menu you were in. A network icon is always visible and lists recent interruptions.
- Backup of hosts, passwords, keys, snippets and settings in a password-protected file.
- Optional lock with fingerprint or PIN.
- Telnet for routers, switches and devices without SSH: `telnet host` or `telnet host port`. It is not encrypted, and the app says so.
- Local shell: the Android shell on the device, with no network and no root.

Each host has a Protocol: SSH, Mosh, Telnet or Local.

Mosh is chosen as the host protocol. The server needs the `mosh` package and open UDP ports 60000–61000. Mosh only sends the screen, so there is no scrollback, and it cannot be combined with a jump host.

Passwords and private keys are encrypted with an AES key held in the Android Keystore. Server keys must be accepted on first connection, and a changed key stops the connection. Backups are encrypted with AES-256-GCM and a key derived from the password (PBKDF2, 600,000 rounds). No data is collected.

## Support the project

BoxShell is free, open source and has no ads. If you find it useful, you can buy me a coffee on Ko-fi.

[![Support me on Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/marcosbox)

## Build

Build with `./gradlew assembleGithubRelease`. MIT License.
