#!/bin/bash
# Cartella dell'utente che si vede nelle schermate dello store.
set -e
umask 022
cd /home/marco
setfacl -Rbk . 2>/dev/null || true
find . -mindepth 1 -delete
mkdir logs photos www
seq 9000 > notes.txt
seq 300 > docker-compose.yml
seq 120 > backup.sh; chmod +x backup.sh
seq 90000 > www/index.html
touch .hushlogin
cat > .bash_profile <<'X'
PS1='\[\e[1;32m\]marco@server\[\e[0m\]:\[\e[1;34m\]\w\[\e[0m\]\$ '
alias ls='ls --color=always'
X
chown -R marco:marco .
