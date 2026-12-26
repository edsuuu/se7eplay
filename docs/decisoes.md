# Decisões

- **Abertura em 3D.** O spawn é montado no navegador com as medidas de `Builder.java`, num worker. Sem JavaScript, sem WebGL, com movimento reduzido ou se o script falhar entra a foto, na altura de uma tela só.
- **Texturas próprias.** Nenhum arquivo de textura do jogo vai para o git: `tools/make_blocks.py` desenha todas.
- **Copiar o IP** usa `document.execCommand('copy')`, porque a área de transferência moderna só existe em HTTPS e o site pode rodar em HTTP.
- **Fotos do jogo sem ampliar.** A menor tem 630x346, então o portal é deitado (5:3) e para em 680 px. O movimento da rolagem aproxima o portal inteiro, não a foto.
- **Licença do three.js** fica no próprio pacote gerado, pelo comentário legal que o Vite removia.
- **Telas conferidas no GitHub Actions** (`telas.yml`), com os pacotes reais de `plugin/config.yml` num banco SQLite descartável.
- **`/design-system` só abre com `APP_ENV=local`.**
- **Página do projeto sem 3D ao vivo.** `page/` mostra a cena da loja gravada em quadros, que a rolagem passa. Não esquenta o computador; custa cerca de 14 MB no repositório, dos quais 12 MB são os quadros do voo.
- **Títulos da página** usam só os 16 sinais de `Builder.FONT`, montados por `tools/page_signs.py`. O workflow `pagina` falha se a fonte do plugin mudar e os letreiros não.
- **Imagens da página** saem do workflow `telas` disparado à mão (`gh workflow run telas.yml`), no artefato `pagina-midia`. Quem baixa olha e grava em `page/media`. A prévia de link, `previa.jpg`, é um recorte de 1200x630 do primeiro quadro, em JPG porque nem todo serviço aceita WebP. Nenhum print do jogo entra na página.
- **Nome na página.** Se7ePlay no texto; 67Play só nas fotos da loja, até o dono escolher um dos dois. O pedido de exemplo usa o nick inventado `Lia_2014`.
- **A página segue o claro e o escuro do sistema**, sem botão.
- **Pagamento simulado só fora de produção.** A regra fica em `config/store.php`, então a loja e o aviso da tela leem o mesmo valor.
- **Administrador em produção** usa `ADMIN_SEED_PASSWORD`; vazia, a senha é aleatória e não é mostrada, para não ficar em log. Conta que já existe não é alterada.
