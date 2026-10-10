#!/bin/sh
# Compila o plugin contra as libs do próprio Paper (sem Maven/Gradle) e instala em server/plugins
set -e
cd "$(dirname "$0")"
CP=$( (find ../server/libraries ../server/versions -name '*.jar'; find ../server/plugins -maxdepth 1 -name 'worldedit*.jar' -o -maxdepth 1 -name 'FastLogin*.jar') | tr '\n' ':')
rm -rf out && mkdir -p out
javac --release 25 -nowarn -Xlint:none -encoding UTF-8 -cp "$CP" -d out src/se7e/*.java
cp plugin.yml config.yml out/
mkdir -p ../server/plugins
jar cf ../server/plugins/Se7ePlay.jar -C out .
echo "OK -> server/plugins/Se7ePlay.jar"
