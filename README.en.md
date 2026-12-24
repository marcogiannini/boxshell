# BoxShell

A fast, lightweight SSH and Telnet client for Android, in Italian and English.
Inspired by the features of [ConnectBot](https://github.com/connectbot/connectbot), written from scratch.

[Italiano](README.md)

- Saved hosts with names and colors, search, quick connect by typing `user@host:port`.
- Several sessions in tabs, kept alive in the background, with automatic reconnection.
- xterm terminal with 256 colors and truecolor, 10,000 lines of scrollback, six themes, pinch zoom, text selection, links, mouse support.
- Key bar with Esc, Tab, Ctrl, Alt and arrows; F1–F12 and symbols from the menu.
- Ed25519, ECDSA and RSA keys, generated on the phone or imported (OpenSSH, PEM, PuTTY).
- Guided view for text-based business applications: menus, prompts and function keys become buttons and fields. Hardware keys and barcode scanners keep working.
- Local, remote and dynamic (SOCKS5) tunnels, jump host.
- Snippets and commands to run after sign-in.

- Telnet for routers, switches and devices without SSH: `telnet host` or `telnet host port`. It is not encrypted, and the app says so.

Not included yet: Mosh, local shell, file transfer.

Passwords and private keys are encrypted with an AES key held in the Android Keystore. Server keys must be accepted on first connection, and a changed key stops the connection. No data is collected.

## Support the project

BoxShell is free, open source and has no ads. If you find it useful, you can buy me a coffee on Ko-fi.

[![Support me on Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/marcosbox)

## Build

Build with `./gradlew assembleGithubRelease`. MIT License.
