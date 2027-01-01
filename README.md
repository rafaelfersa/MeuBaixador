# Meu Baixador

Aplicativo Android para baixar vídeos e áudios de sites públicos (YouTube,
Instagram e muitos outros), **sem propaganda**. Baseado no projeto de código
aberto [yt-dlp](https://github.com/yt-dlp/yt-dlp).

## Recursos
- Colar link ou receber por "Compartilhar" de outros apps
- Qualidades: melhor, 1080p, 720p, 480p ou só áudio (MP3)
- Download em segundo plano, com barra de progresso e opção de cancelar
- Stories do Instagram, de uma pessoa por vez: o app lista os que estão no ar (vídeo ou foto, inclusive Melhores Amigos que a conta conectada pode ver) e você marca quais baixar
- Salva em `Downloads/MeuBaixador`

## Segurança e privacidade
- Pede apenas internet, notificação e (no Android 9 ou anterior) acesso a
  arquivos para salvar os vídeos.
- **Não** tem acesso à câmera, ao microfone, à localização, aos contatos
  nem a SMS — essas permissões estão bloqueadas no projeto.
- O motor de download (yt-dlp) só é atualizado a partir do GitHub oficial e
  apenas se o código de verificação (SHA-256) conferir.
- Reels que exigem login usam a sessão já salva. Publicações restritas a Melhores Amigos não são baixadas. Stories de Melhores Amigos aparecem na lista quando a conta conectada pode vê-los, e só baixam se forem marcados.
- O login do Instagram só é pedido para stories. A senha é digitada na página do
  Instagram; o app guarda apenas a sessão, na área privada, até a pessoa sair.
- Só baixa de endereços `https://` e só salva vídeo, áudio e fotos de stories.

## O que NÃO faz
- Não baixa de serviços com proteção contra cópia, como Netflix.
- No Instagram, posts e reels de Melhores Amigos não são baixados. Stories exigem login.
- Não baixa destaques, nem stories que você não marcou.

## Como compilar
Precisa do Android SDK (API 34) e do JDK 17.

```
./gradlew assembleRelease
```

Para assinar, informe a chave:
```
./gradlew assembleRelease -PchaveArquivo=/caminho/meubaixador.jks -PchaveSenha=SUA_SENHA
```
A chave de assinatura **não** faz parte deste repositório e deve ser guardada
em local seguro: sem ela não é possível lançar atualizações que instalem por
cima do app já instalado.

## Aviso
Baixe apenas conteúdo que seja seu ou que você tenha permissão para baixar,
respeitando os termos de cada site e os direitos autorais.
