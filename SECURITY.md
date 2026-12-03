# Segurança

## Como relatar uma vulnerabilidade

**Não abra uma issue pública.** Use o relato privado do GitHub: na aba **Security** do repositório, clique em **Report a vulnerability** ([abrir o formulário](https://github.com/arthur-souto/prumo/security/advisories/new)).

Inclua o que puder:

- o que a falha permite fazer;
- os passos para reproduzir;
- a versão ou o commit testado;
- uma sugestão de correção, se tiver.

O projeto é mantido no tempo livre, sem prazo garantido de resposta. Peça que a falha fique em sigilo até a correção ser publicada.

Teste só em uma instância sua.

## Versões com correção

As correções entram na `main` e na versão mais recente. Não há correções retroativas para versões anteriores.

## Antes de expor uma instância

O começo rápido (`docker-compose.quickstart.yml`) foi feito para a própria máquina: o banco usa uma senha fixa, sem porta publicada, e os cookies de sessão não exigem HTTPS. Para expor, remova `SESSION_COOKIE_SECURE`, troque a senha e sirva por HTTPS.

Os valores de `.env.example` e do `docker-compose.yml` foram feitos para a máquina local e são públicos. Antes de abrir o Prumo para a rede:

- **Troque as senhas padrão** do banco (`POSTGRES_PASSWORD` e `DATASOURCE_PASSWORD`) e, se usar o RustFS, `RUSTFS_ACCESS_KEY`, `RUSTFS_SECRET_KEY` e as variáveis `PRUMO_STORAGE_S3_*` correspondentes.
- **Gere as suas chaves:** o par JWT e a `PRUMO_ENCRYPTION_KEY`, como no [Guia de desenvolvimento](docs/guia-de-desenvolvimento.md#chaves-jwt). Guarde a chave de cifragem: sem ela, os tokens do GitHub salvos não podem ser lidos.
- **Use um OAuth App próprio** no GitHub, com a URL do seu domínio.
- **Sirva por HTTPS.** Em produção, os cookies de sessão do front só são enviados por HTTPS.
- **Não exponha o banco nem o bucket.** Por padrão eles escutam só em `127.0.0.1`.
- **Lembre o que é público:** qualquer pessoa que alcance o backend pode criar uma conta local e abrir o Swagger (`/swagger-ui.html`). Se isso não for o que você quer, restrinja o acesso no proxy ou na rede.
- **Rode uma instância só** do backend e do front (veja [Uma réplica só](README.md#uma-réplica-só)).
