#!/bin/sh
# Reinicia o servidor em segundo plano; comandos de console: echo "comando" >> console.in (o plugin lê o arquivo)
cd "$(dirname "$0")"
touch console.in
if pgrep -f "paper.jar" >/dev/null; then
  echo "stop" >> console.in
  while pgrep -f "paper.jar" >/dev/null; do sleep 1; done
fi
: > server.log # zera antes, senão o "Done (" do log antigo engana a espera
nohup ./start.sh < /dev/null > server.log 2>&1 &
until grep -q "Done (" server.log 2>/dev/null; do sleep 1; done
echo "servidor no ar"
