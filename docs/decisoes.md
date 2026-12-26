# Decisões

- **Abertura em 3D.** O spawn é montado no navegador com as medidas de `Builder.java`, num worker. Sem WebGL ou com movimento reduzido entra a foto, na altura de uma tela só.
- **Texturas próprias.** Nenhum arquivo de textura do jogo vai para o git: `tools/make_blocks.py` desenha todas.
- **Copiar o IP** usa `document.execCommand('copy')`, porque a área de transferência moderna só existe em HTTPS e o site pode rodar em HTTP.
- **Telas conferidas no GitHub Actions** (`telas.yml`), com os pacotes reais de `plugin/config.yml` num banco SQLite descartável.
- **`/design-system` só abre com `APP_ENV=local`.**
