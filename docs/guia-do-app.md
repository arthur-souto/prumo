# Guia do app

Como rodar o Prumo inteiro no Docker, para usar. Para mexer no código, veja o [Guia de desenvolvimento](guia-de-desenvolvimento.md). A explicação das telas está na aba **Documentação**, dentro do app.

## Instalar e abrir

Você precisa apenas do [Docker](https://docs.docker.com/get-docker/) com o Compose. Na raiz do projeto:

```shell
docker compose -f docker-compose.quickstart.yml up -d --build --wait
```

Abra http://localhost:7300 e crie uma conta com e-mail e senha. A primeira execução compila o back end e o front, e leva alguns minutos.

Sobem o banco, o back end e o front. Só o front ocupa uma porta no seu computador, a **7300**, e apenas em `localhost`. As chaves JWT e a chave de cifragem são geradas na primeira execução e guardadas num volume.

## No dia a dia

| Para | Comando |
|---|---|
| Subir | `docker compose -f docker-compose.quickstart.yml up -d --build --wait` |
| Ver o estado | `docker compose -f docker-compose.quickstart.yml ps` |
| Ver os logs | `docker compose -f docker-compose.quickstart.yml logs -f` |
| Parar, **mantendo os dados** | `docker compose -f docker-compose.quickstart.yml down` |
| Apagar o app **e todos os dados dele** | `docker compose -f docker-compose.quickstart.yml down -v` |

**Cuidado com o `-v`:** ele apaga banco, evidências e chaves, sem volta. Use só para começar do zero.

Se você ativou o [login com GitHub](#login-com-github), inclua o `--env-file` em todo comando `up`.

## Atualizar

```shell
git pull
docker compose -f docker-compose.quickstart.yml up -d --build --wait
```

O `--build` reconstrói as imagens com o código novo. Os dados são mantidos, e as migrations do banco rodam sozinhas. Faça um [backup](#backup) antes, para poder voltar atrás se algo der errado.

## Login com GitHub

É opcional. Sem ele, o botão do GitHub não aparece e o app funciona com e-mail e senha.

1. Em https://github.com/settings/developers, clique em **New OAuth App** e preencha:
   - **Homepage URL:** `http://localhost:7300`
   - **Authorization callback URL:** `http://localhost:7300/login/oauth2/code/github`
2. Gere um **Client secret** e crie o arquivo `~/.prumo-quickstart.env`, **fora do projeto**, com:

   ```shell
   QUICKSTART_GITHUB_CLIENT_ID=<client id>
   QUICKSTART_GITHUB_CLIENT_SECRET=<client secret>
   ```

3. Suba o app apontando para o arquivo:

   ```shell
   docker compose --env-file ~/.prumo-quickstart.env -f docker-compose.quickstart.yml up -d --build --wait
   ```

Se subir sem o `--env-file`, o app volta sem o botão do GitHub; os dados não mudam.

O login com GitHub é diferente da **integração com repositórios e pull requests**, que usa um personal access token salvo em **Configurações**, dentro do app.

## Conectar um agente de IA

O app no Docker já traz o [servidor MCP](mcp.md) em `http://localhost:7300/mcp`. Crie um token **Só leitura** (ou **Leitura e escrita**, se o agente deve atualizar o quadro) em **Configurações → Tokens de acesso pessoais** e registre no agente. No Claude Code:

```shell
claude mcp add --transport http prumo http://localhost:7300/mcp --header "Authorization: Bearer $PRUMO_TOKEN"
```

Em [outra porta](#outra-porta), troque o `7300` no endereço.

## Outra porta

```shell
QUICKSTART_PORT=7400 docker compose -f docker-compose.quickstart.yml up -d --build --wait
```

Use a variável em todo comando `up` (ou coloque-a no `~/.prumo-quickstart.env`) e a mesma porta nas URLs do OAuth App.

## Backup

Com o app no ar, na raiz do projeto:

```shell
docker compose -f docker-compose.quickstart.yml exec -T prumo-database pg_dump -Fc -U app -d prumo_db > ~/prumo-banco.dump
docker compose -f docker-compose.quickstart.yml exec -T prumo-backend tar -C /data/evidencias -cf - . > ~/prumo-evidencias.tar
docker compose -f docker-compose.quickstart.yml exec -T prumo-backend cat /secrets/encryption-key > ~/prumo-chave
```

Os três arquivos têm dados pessoais ou segredos: guarde-os num lugar seguro. Sem a chave, os tokens do GitHub salvos no banco não podem ser lidos.

## Trazer os dados do desenvolvimento

Copia o que existe no seu ambiente de [desenvolvimento](guia-de-desenvolvimento.md) para o app no Docker. É uma cópia, não uma sincronização, e **substitui todo o banco do app**. O desenvolvimento é apenas lido.

Vale para o desenvolvimento com evidências no disco, em `data/evidencias` (o padrão com `./mvnw spring-boot:run`). Suba o app uma vez antes e rode na raiz do projeto, um passo de cada vez, parando se algum falhar.

```shell
docker compose up -d --wait prumo-database
docker compose exec -T prumo-database sh -c 'pg_dump -Fc -U "$POSTGRES_USER" -d "$POSTGRES_DB"' > ~/prumo-dev.dump
docker compose -f docker-compose.quickstart.yml stop prumo-front prumo-backend
docker compose -f docker-compose.quickstart.yml exec -T prumo-database sh -c 'dropdb -U app --force prumo_db && createdb -U app prumo_db'
docker compose -f docker-compose.quickstart.yml exec -T prumo-database pg_restore -U app -d prumo_db --no-owner --no-privileges --exit-on-error --single-transaction < ~/prumo-dev.dump
docker compose -f docker-compose.quickstart.yml run --rm --no-deps -T -u root -v "$PWD/data/evidencias:/origem:ro" --entrypoint sh prumo-backend -c 'cp -R /origem/. /data/evidencias/ && chown -R 10001:10001 /data/evidencias'
grep '^PRUMO_ENCRYPTION_KEY=' .env | tail -1 | cut -d= -f2- | tr -d '\r' | docker compose -f docker-compose.quickstart.yml run --rm --no-deps -T --entrypoint sh prumo-secrets -c 'cat > /secrets/encryption-key'
docker compose -f docker-compose.quickstart.yml start prumo-backend prumo-front
rm ~/prumo-dev.dump
```

- Pule a linha do `grep` se o seu `.env` não tiver `PRUMO_ENCRYPTION_KEY` preenchida.
- Entre com o mesmo e-mail e senha. Contas que só usam GitHub precisam do [login com GitHub](#login-com-github).
- Se os repositórios derem erro de token, salve o token de novo em **Configurações**.

## Problemas comuns

| Sintoma | O que fazer |
|---|---|
| `port is already allocated` | Outro programa usa a 7300. Veja [Outra porta](#outra-porta) |
| Meus dados não aparecem | O app no Docker e o desenvolvimento têm bancos separados. Veja [Trazer os dados do desenvolvimento](#trazer-os-dados-do-desenvolvimento) |
| O botão do GitHub não aparece | Suba com o `--env-file` ([Login com GitHub](#login-com-github)) |
| O GitHub recusa o login | Confira o callback do OAuth App (com a porta certa) e o Client secret |
| O `up` falha ou um serviço não fica saudável | Veja os logs |

## Limites

Este modo foi feito para a própria máquina. Antes de expor na rede, leia o [SECURITY.md](../SECURITY.md#antes-de-expor-uma-instância). O app roda em [uma instância só](../README.md#uma-réplica-só).
