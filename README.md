# PULSE FF • Site de likes por UID

Projeto Node.js para Render. Não exige bibliotecas externas.

## Publicação
- Runtime Node, build \`echo ready\`, start \`npm start\`, health check \`/api/health\`.
- Configure \`EMON_API_KEY\` e \`SITE_ACCESS_TOKEN\` como variáveis de ambiente na Render.
- Opcional \`EMON_LIKE_PACKAGE=100\`.
- A chave é obtida separadamente com o provedor em https://api.freefirelike.com/docs.
- Sem essas duas variáveis, o site publica mas não envia likes.
- A API pode cobrar por chamada e o envio só é confirmado pelo provedor, não por testes locais.
- Proteja o código de acesso e a chave. Nunca os publique no GitHub.
