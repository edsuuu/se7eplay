# Decisões

- **Abertura em 3D.** O spawn é montado no navegador com as medidas de `Builder.java`, num worker. Sem JavaScript, sem WebGL, com movimento reduzido ou se o script falhar entra a foto, na altura de uma tela só.
- **Texturas próprias.** Nenhum arquivo de textura do jogo vai para o git: `tools/make_blocks.py` desenha todas.
- **Copiar o IP** usa `document.execCommand('copy')`, porque a área de transferência moderna só existe em HTTPS e o site pode rodar em HTTP.
- **Fotos do jogo sem ampliar.** A menor tem 630x346, então o portal é deitado (5:3) e para em 680 px. O movimento da rolagem aproxima o portal inteiro, não a foto.
- **Licença do three.js** fica no próprio pacote gerado, pelo comentário legal que o Vite removia.
- **Telas conferidas no GitHub Actions** (`telas.yml`), com os pacotes reais de `plugin/config.yml` num banco SQLite descartável.
- **`/design-system` só abre com `APP_ENV=local`.**
