@echo off
rem Sobe o site da loja VIP em http://localhost:8000 (rode "composer setup" e "php artisan migrate" na primeira vez)
cd /d "%~dp0"
php artisan serve --port=8000
