# Guia de desenvolvimento

Como rodar o Prumo a partir do código, para mexer nele. Para apenas usar o app, veja o [Guia do app](guia-do-app.md).

| | Desenvolvimento | [App no Docker](guia-do-app.md) |
|---|---|---|
| Front | http://localhost:3000 | http://localhost:7300 |
| Back end | porta 8080 | só dentro do Docker |
| Banco | porta 5433 | só dentro do Docker |
| Dados | volume `prumo_prumo-db-data` e pasta `data/` | volumes `prumo-quickstart_*` |
| Configuração | `.env`, `frontend/.env.local` e `keys/` | gerada sozinha; GitHub num arquivo à parte |

Os dois podem rodar ao mesmo tempo e **não compartilham dados**.

## Começando

Para mexer no código você precisa de Java 25, Node 26 e Docker. Siga na ordem: arquivo `.env`, chaves JWT, banco e back end, front.

```shell
cp .env.example .env
openssl rand -base64 32   # coloque o resultado em PRUMO_ENCRYPTION_KEY, no .env
```

A `PRUMO_ENCRYPTION_KEY` cifra os tokens do GitHub guardados no banco; sem ela, só a integração com o GitHub fica desligada.

## Configuração do login com GitHub

O login com GitHub é **opcional**: sem as credenciais, o app funciona com e-mail e senha. Para ativá-lo, cada instância do Prumo precisa do próprio OAuth App:

1. Acesse https://github.com/settings/developers e clique em **New OAuth App**.
2. Preencha:
   - **Homepage URL:** `http://localhost:8080`
   - **Authorization callback URL:** `http://localhost:8080/login/oauth2/code/github`
3. Registre o app, copie o **Client ID** e gere um **Client secret**.
4. No `.env`, preencha:

```shell
GITHUB_CLIENT_ID=<client id>
GITHUB_CLIENT_SECRET=<client secret>
```

O `.env` não é versionado e é lido automaticamente pela aplicação ao iniciar pela raiz do projeto. Em produção, use outro OAuth App com a URL e o callback do domínio real.

## Chaves JWT

Os access tokens são JWT assinados com RS256. Gere o par de chaves uma vez (a pasta `keys/` não é versionada):

```shell
mkdir -p keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/private.pem
openssl rsa -pubout -in keys/private.pem -out keys/public.pem
```

No Linux, se o back end rodar em Docker com o `docker-compose.yml` de desenvolvimento, o contêiner precisa conseguir ler a chave: `chmod 644 keys/private.pem` (o [app no Docker](guia-do-app.md) não tem esse passo).

Outros caminhos podem ser definidos em `JWT_PRIVATE_KEY_PATH` e `JWT_PUBLIC_KEY_PATH`. Sem as chaves a aplicação não sobe. Para validar tokens em outros serviços, use a chave pública publicada em `/.well-known/jwks.json`.

## Banco de dados e back end

Suba o PostgreSQL local (usa o mesmo `.env`):

```shell
docker compose up -d
```

```shell
./mvnw spring-boot:run
```

Ou suba o backend em Docker junto com o banco (o front continua com `npm run dev`):

```shell
docker compose --profile app up -d --build
```

A imagem roda com um usuário sem privilégios e guarda as evidências no volume `prumo-evidencias`. **`docker compose down -v` apaga o banco e as evidências.** Detalhes, bind mount e backup em [evidencias.md](evidencias.md#docker).

Para guardar as evidências num bucket S3 local em vez do disco, suba o RustFS (o bucket `prumo-evidencias` é criado sozinho) e use `PRUMO_STORAGE_DRIVER=s3` com as variáveis `PRUMO_STORAGE_S3_*` do `.env.example`:

```shell
docker compose --profile s3 up -d
```

Passo a passo em [storage-de-evidencias.md](storage-de-evidencias.md#driver-s3-passo-a-passo).

## Front end (Next.js)

O front fica em `frontend/` e funciona como BFF: os tokens ficam em cookies `httpOnly` e nunca chegam ao JavaScript do navegador. Todo o design vem de `frontend/src/styles/token.css`.

```shell
cd frontend
cp .env.example .env.local
npm install
npm run dev
```

Telas: `/login`, `/register`, `/` (workspaces), `/docs` (documentação), `/settings` (perfil, senha e token do GitHub), `/workspaces/{id}` (configurações), `/board`, `/backlog`, `/repositories` e `/subtasks/{key}`. O callback do GitHub é `/auth/callback`, então mantenha `FRONTEND_OAUTH_CALLBACK_URL=http://localhost:3000/auth/callback` no backend (para outro endereço, veja [rede-local.md](rede-local.md)). O front encaminha `/oauth2/*` e `/login/oauth2/*` ao backend, por isso o login com GitHub começa e termina na origem do front.

### Testes do front

Os testes usam Vitest com jsdom e Testing Library, e ficam ao lado do código (`*.test.ts` e `*.test.tsx`).

```shell
npm test               # roda uma vez
npm run test:watch     # roda de novo a cada mudança
npm run coverage       # relatório em frontend/coverage/index.html
npm run lint           # ESLint; o CI falha com qualquer aviso
```

Os auxiliares ficam em `frontend/src/test`:
- `renderWithProviders` renderiza com os mesmos providers do app (i18n, toasts e tooltips) e devolve uma sessão do `user-event`;
- `mockFetch` responde às chamadas de `fetch` por método e caminho;
- `router` é um falso de `next/navigation`, ligado para todos os testes;
- `story()` e `board()` montam dados de exemplo.

### Acesso pela rede local (opcional)

Por padrão tudo responde só em `localhost`: o front (`npm run dev`), o backend (`SERVER_ADDRESS=127.0.0.1`) e o banco (`POSTGRES_BIND=127.0.0.1`). Para outros computadores da rede usarem o app, rode `npm run dev:lan` e abra o endereço `Network: http://<ip>:3000` que o Next mostra. O login com GitHub a partir de outro computador precisa de configuração extra. Para desfazer, volte a usar `npm run dev`. Para alternar rápido entre o modo local e o de rede (credenciais OAuth e URLs incluídas) use `scripts/mode.sh local|lan|status`. O passo a passo, todas as variáveis e a solução de problemas estão em [rede-local.md](rede-local.md).

## Idiomas

O front fala inglês e português. O idioma vem do cookie `prumo_lang`; na primeira visita é escolhido pelo `Accept-Language` do navegador (qualquer variante de `pt` vira português, o resto vira inglês). O seletor fica no rodapé do login/cadastro e na barra superior. O BFF repassa o idioma ao backend, então as mensagens de validação também mudam. Os textos ficam em `frontend/src/i18n/en.ts` e `pt.ts`: para adicionar um idioma, crie o catálogo novo (o TypeScript exige as mesmas chaves do inglês) e registre-o em `core.ts`.

Uma mensagem que depende de um número pode ter duas formas: `{ one: "{count} história", other: "{count} histórias" }`. A forma `one` vale só para 1, e qualquer outro número usa `other` ("0 histórias", como se diz em inglês e no português do Brasil). O número é o `count`; quando a concordância depende de outro valor, ele é indicado em `by`, como em `{ by: "failed", one: "{failed} de {count} não pôde…", other: "…" }`. Cada idioma usa plural onde a gramática pede, mesmo que o inglês não use: "{count} selected" é texto simples em inglês, mas tem duas formas em português ("1 selecionada", "2 selecionadas").

## Testes do back end

Para compilar e testar:

```shell
./mvnw verify
```

O `verify` roda os testes unitários (`*Test`) e os de integração (`*IT`, que precisam do Docker para o Testcontainers) e gera o relatório de cobertura em `target/site/jacoco/index.html`. A linha de base e as lacunas estão em [cobertura.md](cobertura.md).

## No dia a dia

```shell
docker compose up -d        # banco
./mvnw spring-boot:run      # back end
```

Em outro terminal:

```shell
cd frontend && npm run dev
```

Para parar, use `Ctrl+C` no back end e no front e `docker compose stop` no banco. **`docker compose down -v` apaga o banco.**

Depois de um `git pull`, reinicie o back end (as migrations do banco rodam sozinhas) e o `npm run dev`. Rode `npm install` no `frontend/` se o `package-lock.json` mudou. Nenhuma imagem Docker precisa ser reconstruída, a não ser que você rode o back end com `--profile app`: aí repita o `up` com `--build`.

## Antes de abrir um pull request

Veja as verificações e as convenções no [CONTRIBUTING.md](../CONTRIBUTING.md).
