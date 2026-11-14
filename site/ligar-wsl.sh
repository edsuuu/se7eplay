#!/usr/bin/env bash
# sobe o site no WSL; o opcache segura os arquivos PHP na memória (ler de /mnt/c a cada pedido deixava cada página com 5-9 s)
if (echo > /dev/tcp/127.0.0.1/8000) 2>/dev/null; then echo "O site já está no ar: http://localhost:8000"; exit 0; fi
mkdir -p "$HOME/.config/67play-php"
printf 'opcache.enable_cli=1\nopcache.validate_timestamps=1\nopcache.revalidate_freq=2\nopcache.memory_consumption=256\nopcache.max_accelerated_files=50000\n' > "$HOME/.config/67play-php/99-site.ini"
export PHP_INI_SCAN_DIR=":$HOME/.config/67play-php"
cd /mnt/c/Users/edsu/Desktop/Servidor/se7eplay/site || exit 1
exec php artisan serve --host=0.0.0.0 --port=8000
