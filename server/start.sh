#!/bin/sh
# Liga o servidor Se7ePlay (2 GB de RAM)
cd "$(dirname "$0")"
exec java -Xms1G -Xmx2G -XX:+UseG1GC -jar paper.jar --nogui
