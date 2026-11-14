#!/usr/bin/env bash
# Liga o 67Play no Linux: MySQL (Docker), o pacote de textura (porta 8124) e o servidor.
# O console do servidor fica neste terminal; "stop" desliga (o pacote de textura desliga junto).
cd "$(dirname "$0")"
aberta() { (echo > "/dev/tcp/127.0.0.1/$1") 2>/dev/null; }

command -v docker >/dev/null && docker start mysql_container >/dev/null 2>&1
echo "Esperando o MySQL (porta 3306)..."
for _ in $(seq 60); do aberta 3306 && break; sleep 1; done
aberta 3306 || echo "AVISO: o MySQL não respondeu em 60 s. O servidor liga, mas sem banco de dados."

# pacote de textura obrigatório (server.properties aponta pra http://127.0.0.1:8124/se7e.zip)
if ! aberta 8124; then
  python3 -m http.server 8124 --bind 127.0.0.1 --directory server/resourcepack >/dev/null 2>&1 &
  PACK=$!; trap "kill $PACK 2>/dev/null" EXIT
fi

sh server/start.sh
