#!/bin/sh
# Reinicia o servidor em segundo plano; comandos de console: echo "comando" > console.in
cd "$(dirname "$0")"
[ -p console.in ] || mkfifo console.in
if pgrep -f "paper.jar" >/dev/null; then
  echo "stop" > console.in
  while pgrep -f "paper.jar" >/dev/null; do sleep 1; done
fi
pkill -f "while true; do cat console.in" ; pkill -x cat
: > server.log # zera antes, senão o "Done (" do log antigo engana a espera
nohup sh -c 'while true; do cat console.in; done | ./start.sh > server.log 2>&1' >/dev/null 2>&1 &
until grep -q "Done (" server.log 2>/dev/null; do sleep 1; done
echo "servidor no ar"
