<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="frontend/public/brand/prumo-garca-dark.svg">
    <img src="frontend/public/brand/prumo-garca.svg" alt="Prumo" width="120">
  </picture>
</p>

<h1 align="center">Prumo</h1>

<p align="center">
  <strong>Gestão de projetos para times de software, com o GitHub dentro do fluxo.</strong><br>
  Quadro Kanban, sprints com burndown e velocity, subtarefas que viram branches, pull requests que movem o card sozinhos e histórias em Markdown, prontas para ir e voltar de uma IA.
</p>

<p align="center">
  <a href="https://github.com/arthur-souto/prumo/actions/workflows/ci.yml"><img src="https://github.com/arthur-souto/prumo/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a>
  <img src="https://img.shields.io/badge/Java-25-b07219" alt="Java 25">
  <img src="https://img.shields.io/badge/Spring_Boot-4.1-6db33f" alt="Spring Boot 4.1">
  <img src="https://img.shields.io/badge/Next.js-16-111111" alt="Next.js 16">
  <a href="LICENSE"><img src="https://img.shields.io/badge/licen%C3%A7a-MIT-1d6f5f" alt="Licença MIT"></a>
</p>

<p align="center">
  <img src="docs/imagens/quadro.png" alt="Quadro Kanban do Prumo no tema claro, com a sprint 2 ativa no topo, filtros e cards mostrando sprint, subtarefas, pontos, prioridade, PRs e responsável" width="100%">
</p>

## Destaques

- **Histórias em Markdown:** um clique copia a história inteira (campos, descrição, critérios de aceite, subtarefas com branch e PRs), pronta para colar numa IA; dá para vê-la renderizada ou como código, como no GitHub; e dá para criar uma história completa, com critérios e subtarefas, colando Markdown a partir de um modelo.
- **Tela inicial:** saudação, resumo das histórias concluídas e em aberto, e um card por workspace com progresso, membros e data de criação. Veja [docs/inicio.md](docs/inicio.md).
- **Documentação no app:** a aba **Documentação** (`/docs`) explica o uso por assunto, e a tela inicial traz dicas que levam a cada um.
- **Quadro Kanban** com arrastar e soltar, colunas configuráveis, filtros por sprint, prioridade, label e responsável, e busca com sugestões.
- **Subtarefas ligadas ao GitHub:** cada subtarefa pode criar a própria branch (`feature/PRU-14-...`), uma de cada vez ou várias de uma vez. Os pull requests aparecem nela com o estado e, se a automação estiver ligada, movem a subtarefa e a história sozinhos.
- **Sprints** com planejamento, burndown, velocity e relatório de encerramento.
- **Perfil e papéis:** cada pessoa troca nome, foto e senha em Configurações; donos e admins dão uma foto ao workspace; e todo membro vê quem está no workspace e o que cada papel pode fazer. Veja [docs/perfil.md](docs/perfil.md).
- **Papéis e permissões:** `OWNER`, `ADMIN`, `MEMBER` e `VIEWER` (só leitura), com uma matriz única de permissões verificada no servidor. Excluir histórias é só para admins. Veja [docs/permissoes.md](docs/permissoes.md).
- **Membros:** todo membro vê a equipe com e-mail, papel e data de entrada; donos e admins removem pessoas, e qualquer um (menos o dono) pode sair. Quem sai perde o acesso na hora, as histórias dessa pessoa ficam sem responsável (registrado no histórico), e os comentários e evidências continuam com o nome dela. O workspace nunca fica sem dono ou admin. Veja [docs/membros.md](docs/membros.md).
- **Convites:** donos e admins geram um link de convite (com e-mail opcional e papel de membro ou admin), que vale uma vez e expira em 7 dias. Quem abre o link entra ou se cadastra e já cai no workspace. Veja [docs/convites.md](docs/convites.md).
- **Histórico de atividade** de cada história, com a foto de quem fez cada mudança, o que o GitHub fez sozinho e comentários em Markdown.
- **Evidências:** prints anexados à história (arrastar, colar ou escolher), ligados a um critério de aceite, convertidos para WebP e guardados em disco ou num bucket S3. Veja [docs/evidencias.md](docs/evidencias.md).
- **Cowork (tempo real):** cada aba aberta num workspace recebe as novidades dele ao vivo por um canal SSE autenticado, só para membros, que reconecta sozinho e nunca quebra a tela se cair. Mostra quem está online e o que cada um está vendo, e publica cada mudança no quadro (histórias, subtarefas, comentários) como um evento versionado, na ordem, para o quadro dos colegas se atualizar sem recarregar. Duas pessoas editando a mesma história não se sobrescrevem: o servidor mescla por campo o que não conflita, e a tela mostra as diferenças para decidir quando as duas mudaram o mesmo campo, com aviso de quem está editando o quê. Veja [docs/cowork.md](docs/cowork.md).
- **Português e inglês**, tema claro e escuro.

### Histórias em Markdown, de ida e volta com a IA

Copie a história inteira (campos, descrição, critérios de aceite, subtarefas com branch e PRs) com um clique e cole numa IA. O que ela devolver, no mesmo formato, vira uma história nova, já com critérios e subtarefas. Veja os detalhes em [User stories e quadro Kanban](#user-stories-e-quadro-kanban).

<table>
  <tr>
    <td width="50%">
      <img src="docs/imagens/markdown-visualizar.png" alt="Janela PRU-38 em Markdown com as abas Visualizar e Código, mostrando a história renderizada: campos, descrição, critérios de aceite como caixas de seleção e subtarefas com a branch, e o botão Copiar como Markdown">
      <p align="center"><sub><b>Ver e copiar</b>: a história renderizada ou como código, como no GitHub, pronta para colar numa IA.</sub></p>
    </td>
    <td width="50%">
      <img src="docs/imagens/markdown-criar-historia.png" alt="Janela Criar história na aba Markdown, com o modelo preenchido (título, prioridade, pontos, labels, descrição, critérios e subtarefas) e o resumo Cria Título da história com 3 critérios e 2 subtarefas">
      <p align="center"><sub><b>Criar por Markdown</b>: parta do modelo ou cole uma história; critérios e subtarefas vêm juntos.</sub></p>
    </td>
  </tr>
</table>

### Tela inicial

<p align="center">
  <img src="docs/imagens/inicio.png" alt="Tela inicial do Prumo no tema claro, com a saudação Olá, Arthur, o resumo 12 de 16 histórias concluídas e 4 em aberto, o botão Criar workspace, uma ilustração isométrica de um time diante de um quadro, a busca, os cards dos workspaces Prumo e HexBank com progresso e membros e o card Criar novo workspace" width="100%">
</p>

### Mais telas

<table>
  <tr>
    <td width="50%">
      <img src="docs/imagens/sprints.png" alt="Tela de sprints no tema claro, com a sprint 1 e suas cinco histórias concluídas e o backlog vazio">
      <p align="center"><sub><b>Planejamento</b>: a sprint ativa, os pontos por status e o backlog.</sub></p>
    </td>
    <td width="50%">
      <img src="docs/imagens/relatorio-da-sprint.png" alt="Relatório da sprint encerrada, com 23 pontos concluídos, o gráfico de burndown e os pontos por status">
      <p align="center"><sub><b>Relatório da sprint</b>: burndown, entrega e pontos por status e por responsável.</sub></p>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/imagens/subtarefas-e-prs.png" alt="Subtarefas de uma história, cada uma com a branch criada e o pull request mergeado">
      <p align="center"><sub><b>Subtarefas</b>: a branch de cada uma e o PR com o estado, atualizados pelo GitHub.</sub></p>
    </td>
    <td width="50%">
      <img src="docs/imagens/atividade.png" alt="Histórico de atividade de uma história, com mudanças feitas por uma pessoa e pela automação do GitHub">
      <p align="center"><sub><b>Atividade</b>: quem mudou o quê, inclusive o que o GitHub moveu sozinho.</sub></p>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/imagens/evidencias-galeria.png" alt="Seção Evidências de uma história, com o botão Adicionar imagens, a área para arrastar ou colar prints e três miniaturas">
      <p align="center"><sub><b>Evidências</b>: arraste, cole um print ou escolha arquivos.</sub></p>
    </td>
    <td width="50%">
      <img src="docs/imagens/evidencia-ampliada.png" alt="Evidência ampliada mostrando um print do quadro, com autor, data, tamanho, setas de navegação, Abrir original, lixeira e o seletor Comprova o critério de aceite">
      <p align="center"><sub><b>Evidência ampliada</b>: autor, navegação e o vínculo com um critério de aceite.</sub></p>
    </td>
  </tr>
</table>

## Arquitetura

Back end em Java 25 com Spring Boot 4.1, PostgreSQL e Flyway; front end em Next.js. O back end é hexagonal, com as dependências verificadas no build (veja [Fitness functions](#fitness-functions)).

```
src/main/java/io/github/arthursouto/prumo
├── domain           modelo e regras de negócio, sem frameworks
├── application      casos de uso e portas
└── infrastructure   web, persistência, integrações e configuração
frontend/src         aplicação Next.js
docs                 documentação por assunto
```

A estrutura inicial foi gerada pelo [Archwright](https://github.com/arthur-souto/archwright).

## Como rodar

> Os valores de exemplo (senhas do banco e do RustFS) são públicos e servem só para a máquina local. Antes de expor uma instância, leia [Antes de expor uma instância](SECURITY.md#antes-de-expor-uma-instância).

### Começo rápido (só com Docker)

Você precisa apenas do [Docker](https://docs.docker.com/get-docker/) com o Compose. Na raiz do projeto:

```shell
docker compose -f docker-compose.quickstart.yml up -d --build --wait
```

Abra http://localhost:3000, crie uma conta com e-mail e senha e pronto. A primeira execução compila o back end e o front, e leva alguns minutos. As chaves JWT e a chave de cifragem são geradas sozinhas e guardadas num volume.

| Para | Comando |
|---|---|
| Ver os logs | `docker compose -f docker-compose.quickstart.yml logs -f` |
| Parar | `docker compose -f docker-compose.quickstart.yml down` |
| Atualizar depois de um `git pull` | o mesmo comando `up` acima |
| Apagar tudo, **inclusive banco, evidências e chaves** | `docker compose -f docker-compose.quickstart.yml down -v` |

- **Porta 3000 ocupada:** rode com `QUICKSTART_PORT=3200` antes do comando.
- **Login com GitHub (opcional):** crie um [OAuth App](https://github.com/settings/developers) com a homepage `http://localhost:3000` e o callback `http://localhost:3000/login/oauth2/code/github`, e defina `QUICKSTART_GITHUB_CLIENT_ID` e `QUICKSTART_GITHUB_CLIENT_SECRET` no terminal antes do comando. Sem eles, o botão do GitHub não aparece.
- **Integração com repositórios e PRs:** salve um personal access token em **Configurações**, dentro do app.

O começo rápido é para uso na própria máquina. Antes de expor na rede, leia o [SECURITY.md](SECURITY.md#antes-de-expor-uma-instância).

### Modo de desenvolvimento

Para mexer no código você precisa de Java 25, Node 26 e Docker. Siga na ordem: arquivo `.env`, chaves JWT, banco e back end, front.

```shell
cp .env.example .env
openssl rand -base64 32   # coloque o resultado em PRUMO_ENCRYPTION_KEY, no .env
```

A `PRUMO_ENCRYPTION_KEY` cifra os tokens do GitHub guardados no banco; sem ela, só a integração com o GitHub fica desligada.

### Configuração do login com GitHub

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

### Chaves JWT

Os access tokens são JWT assinados com RS256. Gere o par de chaves uma vez (a pasta `keys/` não é versionada):

```shell
mkdir -p keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/private.pem
openssl rsa -pubout -in keys/private.pem -out keys/public.pem
```

No Linux, se o back end rodar em Docker com o `docker-compose.yml` de desenvolvimento, o contêiner precisa conseguir ler a chave: `chmod 644 keys/private.pem` (o começo rápido não tem esse passo).

Outros caminhos podem ser definidos em `JWT_PRIVATE_KEY_PATH` e `JWT_PUBLIC_KEY_PATH`. Sem as chaves a aplicação não sobe. Para validar tokens em outros serviços, use a chave pública publicada em `/.well-known/jwks.json`.

### Banco de dados e back end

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

A imagem roda com um usuário sem privilégios e guarda as evidências no volume `prumo-evidencias`. **`docker compose down -v` apaga o banco e as evidências.** Detalhes, bind mount e backup em [docs/evidencias.md](docs/evidencias.md#docker).

Para guardar as evidências num bucket S3 local em vez do disco, suba o RustFS (o bucket `prumo-evidencias` é criado sozinho) e use `PRUMO_STORAGE_DRIVER=s3` com as variáveis `PRUMO_STORAGE_S3_*` do `.env.example`:

```shell
docker compose --profile s3 up -d
```

Passo a passo em [docs/storage-de-evidencias.md](docs/storage-de-evidencias.md#driver-s3-passo-a-passo).

### Front end (Next.js)

O front fica em `frontend/` e funciona como BFF: os tokens ficam em cookies `httpOnly` e nunca chegam ao JavaScript do navegador. Todo o design vem de `frontend/src/styles/token.css`.

```shell
cd frontend
cp .env.example .env.local
npm install
npm run dev
```

Telas: `/login`, `/register`, `/` (workspaces), `/docs` (documentação), `/settings` (perfil, senha e token do GitHub), `/workspaces/{id}` (configurações), `/board`, `/backlog`, `/repositories` e `/subtasks/{key}`. O callback do GitHub é `/auth/callback`, então mantenha `FRONTEND_OAUTH_CALLBACK_URL=http://localhost:3000/auth/callback` no backend (para outro endereço, veja [docs/rede-local.md](docs/rede-local.md)). O front encaminha `/oauth2/*` e `/login/oauth2/*` ao backend, por isso o login com GitHub começa e termina na origem do front.

#### Testes do front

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

#### Acesso pela rede local (opcional)

Por padrão tudo responde só em `localhost`: o front (`npm run dev`), o backend (`SERVER_ADDRESS=127.0.0.1`) e o banco (`POSTGRES_BIND=127.0.0.1`). Para outros computadores da rede usarem o app, rode `npm run dev:lan` e abra o endereço `Network: http://<ip>:3000` que o Next mostra. O login com GitHub a partir de outro computador precisa de configuração extra. Para desfazer, volte a usar `npm run dev`. Para alternar rápido entre o modo local e o de rede (credenciais OAuth e URLs incluídas) use `scripts/mode.sh local|lan|status`. O passo a passo, todas as variáveis e a solução de problemas estão em [docs/rede-local.md](docs/rede-local.md).

### Idiomas

O front fala inglês e português. O idioma vem do cookie `prumo_lang`; na primeira visita é escolhido pelo `Accept-Language` do navegador (qualquer variante de `pt` vira português, o resto vira inglês). O seletor fica no rodapé do login/cadastro e na barra superior. O BFF repassa o idioma ao backend, então as mensagens de validação também mudam. Os textos ficam em `frontend/src/i18n/en.ts` e `pt.ts`: para adicionar um idioma, crie o catálogo novo (o TypeScript exige as mesmas chaves do inglês) e registre-o em `core.ts`.

Uma mensagem que depende de um número pode ter duas formas: `{ one: "{count} história", other: "{count} histórias" }`. A forma `one` vale só para 1, e qualquer outro número usa `other` ("0 histórias", como se diz em inglês e no português do Brasil). O número é o `count`; quando a concordância depende de outro valor, ele é indicado em `by`, como em `{ by: "failed", one: "{failed} de {count} não pôde…", other: "…" }`. Cada idioma usa plural onde a gramática pede, mesmo que o inglês não use: "{count} selected" é texto simples em inglês, mas tem duas formas em português ("1 selecionada", "2 selecionadas").

### Testes do back end

Para compilar e testar:

```shell
./mvnw verify
```

O `verify` roda os testes unitários (`*Test`) e os de integração (`*IT`, que precisam do Docker para o Testcontainers) e gera o relatório de cobertura em `target/site/jacoco/index.html`. A linha de base e as lacunas estão em [docs/cobertura.md](docs/cobertura.md).

## Referência

### Autenticação

| Endpoint | Descrição |
|---|---|
| `POST /api/v1/auth/register` | Cria uma conta local |
| `POST /api/v1/auth/login` | Retorna `access_token`, `expires_in` e `refresh_token` |
| `POST /api/v1/auth/refresh` | Recebe `{"refresh_token": "..."}`, rotaciona o refresh token e retorna novos tokens |
| `POST /api/v1/auth/logout` | Recebe `{"refresh_token": "..."}` e revoga o refresh token |
| `GET /api/v1/users/me` | Retorna o usuário do access token (exige `Authorization: Bearer`) |

O access token dura 15 minutos e o refresh token 7 dias, ambos configuráveis. Reusar um refresh token já rotacionado revoga toda a sequência de tokens daquela sessão, inclusive quando duas renovações com o mesmo token chegam ao mesmo tempo: só uma troca o token. No Swagger (`/swagger-ui.html`), use o botão **Authorize** com o `access_token` do login para chamar as rotas protegidas.

### Login com GitHub

1. O front envia o usuário para `GET /oauth2/authorization/github`.
2. Depois de autorizar, o GitHub volta para a aplicação, que busca ou cria o usuário (pelo e-mail verificado principal) e redireciona para `FRONTEND_OAUTH_CALLBACK_URL?code=<código de uso único>`. O código vale 60 segundos e só pode ser usado uma vez.
3. O front troca o código por tokens em `POST /api/v1/auth/oauth/exchange` com `{"code": "..."}`, e recebe o mesmo `access_token`, `expires_in` e `refresh_token` do login local.

Se o login for recusado, o redirect traz `?error=` com um destes valores:

| Erro | Motivo |
|---|---|
| `email_already_registered` | O e-mail já pertence a outra conta. Não há vínculo automático por e-mail, para evitar que alguém assuma uma conta criada com o e-mail de outra pessoa. Entre com a senha e vincule o GitHub (veja abaixo) |
| `email_unavailable` | A conta do GitHub não tem e-mail verificado |
| `account_disabled` | A conta está desativada |
| `oauth_failed` | Falha na autorização com o GitHub |
| `unsupported_provider` | Provedor sem suporte |

### Vincular o GitHub a uma conta existente

Quem já tem conta (por exemplo, criada com senha) vincula o GitHub estando logado, o que prova que a conta é dele:

1. `POST /api/v1/users/me/identities/github/link` (com `Authorization: Bearer`) retorna `{"authorization_path": "/oauth2/authorization/github?link_token=..."}`. O token vale 60 segundos e só pode ser usado uma vez.
2. O front envia o navegador para esse caminho. Depois de autorizar, o redirect para o front traz `?linked=github` ou `?error=<motivo>` (`link_token_invalid`, `identity_already_linked`, `provider_already_linked`).
3. Dali em diante, o login pelo GitHub entra nessa mesma conta.

| Endpoint | Descrição |
|---|---|
| `GET /api/v1/users/me/identities` | Lista os métodos externos vinculados |
| `POST /api/v1/users/me/identities/{provider}/link` | Inicia o vínculo |
| `DELETE /api/v1/users/me/identities/{provider}` | Desvincula. Recusado (422) se for o único jeito de entrar na conta |

### Workspaces

| Endpoint | Descrição |
|---|---|
| `POST /api/v1/workspaces` | Cria um workspace (`name`, `description` opcional). Quem cria vira `OWNER`. O `slug` é gerado do nome |
| `GET /api/v1/workspaces` | Lista os workspaces do usuário, do mais novo para o mais antigo |
| `GET /api/v1/workspaces/{id}` | Busca um workspace. Quem não é membro recebe 404 |
| `PUT /api/v1/workspaces/{id}` | Altera nome e descrição (o slug não muda). `OWNER` e `ADMIN`; `MEMBER` recebe 403 |
| `DELETE /api/v1/workspaces/{id}` | Exclui o workspace e seus vínculos. Só o `OWNER`; os demais recebem 403 |
| `POST /api/v1/workspaces/{id}/avatar` | Envia a foto do workspace (multipart `file`, até 2 MB). `OWNER` e `ADMIN`. Remover: `DELETE` no mesmo caminho |

Papéis por workspace: `OWNER`, `ADMIN`, `MEMBER` e `VIEWER` (veja [docs/permissoes.md](docs/permissoes.md)). Quem não é membro sempre recebe 404, para não revelar que o workspace existe. Excluir um usuário que é dono de workspace é bloqueado pelo banco: o workspace precisa ser excluído antes.

No front, `/` é a [tela inicial](docs/inicio.md), com os workspaces, a busca e o botão **Criar workspace**, e `/workspaces/{id}` mostra os detalhes, os membros (com e-mail, papel e data de entrada, remoção e saída), as configurações (com a foto) e a exclusão com confirmação pelo nome. Perfil, foto, senha e papéis: [docs/perfil.md](docs/perfil.md).

### User stories e quadro Kanban

Cada workspace tem um quadro criado no primeiro acesso, com as colunas *To Do*, *In Progress*, *In Review* e *Done* e um prefixo de chave derivado do nome (ex.: `PRU`, único no sistema). As histórias ganham chaves legíveis (`PRU-12`), numeradas de forma atômica no banco.

| Endpoint (base `/api/v1/workspaces/{id}`) | Descrição |
|---|---|
| `GET /board` | Colunas em ordem e todas as histórias |
| `PUT /board/settings` | Prefixo da chave (travado depois da primeira história), automação com o GitHub e consolidação das histórias (`consolidateStories`). `OWNER`/`ADMIN` |
| `POST /board/columns`, `PUT /board/columns/{id}`, `PUT /board/columns/order`, `DELETE /board/columns/{id}?moveTo=` | Gerência das colunas. `OWNER`/`ADMIN` |
| `POST /stories`, `GET /stories?label=&priority=&q=` | Cria e lista (filtros por label, prioridade e texto) |
| `GET/PUT/DELETE /stories/{key}` | Detalhe, edição e exclusão (a exclusão é só para `OWNER`/`ADMIN`) |
| `PATCH /stories/{key}/checklist/{itemId}` | Marca um critério de aceite |
| `PUT /stories/{key}/assignee` | Define ou remove o responsável (`assigneeId`, um membro do workspace) |
| `GET /members` | Membros do workspace, com `avatarUrl` (foto do GitHub, quando o usuário entrou por ele), `email` e `joinedAt` |
| `PUT /members/{userId}/role` | Troca o papel de alguém para `ADMIN`, `MEMBER` ou `VIEWER` (`OWNER`/`ADMIN`) |
| `GET /activity` | Histórico de trocas de papel do workspace, só para `OWNER`/`ADMIN` |
| `DELETE /members/{userId}`, `DELETE /members/me` | Remove alguém (`OWNER`/`ADMIN`) ou sai do workspace. O dono não sai nem é removido, e sempre sobra um dono ou admin (409 `LAST_ADMIN`). Veja [docs/membros.md](docs/membros.md) |
| `PUT /stories/{key}/move` | Move para uma coluna entre dois vizinhos (`afterStoryId`/`beforeStoryId`); grava só o card movido |

A ordem dos cards usa rank fracionário em base 62 (`Rank`), então mover um card não reescreve os outros; se um rank esgotar, a coluna é reequilibrada. `OWNER`, `ADMIN` e `MEMBER` trabalham com histórias; o `VIEWER` só lê; excluir uma história e mexer na estrutura do quadro exigem `OWNER`/`ADMIN` (veja [docs/permissoes.md](docs/permissoes.md)). Quem não é membro recebe 404. No front, o quadro fica em `/workspaces/{id}/board` (arrastar e soltar, diálogo de detalhe, filtros e busca). Os cards mostram descrição, responsável, progresso das subtarefas (`2/5`) e indicador de PR.

No diálogo da história, o botão **Copiar como Markdown** (também no menu "•••") copia a história inteira para a área de transferência: chave e título, prioridade, pontos, coluna, responsável, sprint, labels e repositório, a descrição como foi escrita, os critérios de aceite como lista de tarefas (`- [x]`), cada subtarefa com status, branch, PRs e descrição, e os PRs ligados só à história. Seções vazias ficam de fora, e o texto usa o que está na tela, inclusive edições ainda não salvas. É feito no front, sem endpoint novo; as subtarefas são lidas na hora do clique, e se não carregarem o texto avisa em vez de dizer que não há nenhuma. A cópia começa ainda no clique (com um `ClipboardItem` que espera o texto), porque alguns navegadores, como o Safari, bloqueiam a área de transferência depois de uma requisição. Se o navegador não deixar copiar (por exemplo, com o front aberto pelo IP da rede em http, onde não existe API de área de transferência), abre uma janela com o texto já selecionado para copiar com Ctrl+C.

O botão **Ver como Markdown** (ícone ao lado, e também no menu "•••") abre o mesmo texto em duas abas, como no GitHub: **Visualizar**, renderizado, e **Código**, o Markdown cru, com o botão de copiar.

Para **criar uma história por Markdown**, use a aba **Markdown** de *Criar história*. Ela já vem com um modelo; o formato é o mesmo da cópia, então dá para colar de volta uma história copiada (ou o que uma IA escreveu a partir dela):

```markdown
# Título da história

- **Prioridade:** Média
- **Pontos:** 3
- **Labels:** backend, frontend

## Descrição

Como [tipo de usuário], quero [objetivo], para [benefício].

## Critérios de aceite

- [ ] Primeiro critério de aceite
- [ ] Segundo critério de aceite
- [ ] Terceiro critério de aceite

## Subtarefas

- [ ] Primeira subtarefa
  Detalhes opcionais, recuados com dois espaços. Aceita Markdown.
- [ ] Segunda subtarefa
```

O título é o cabeçalho `#` (uma chave como `PRU-12:` no começo é descartada). Prioridade, pontos e labels vão na lista logo abaixo; os nomes dos campos, das seções, das prioridades e dos status valem em português ou inglês. Critérios marcados com `[x]` já entram concluídos. Coluna, responsável, sprint, branches e PRs são ignorados, porque pertencem a uma história que já existe; qualquer outra seção `##` entra na descrição. A janela mostra o que vai ser criado ("Cria … com 3 critérios e 2 subtarefas") e tem a aba de pré-visualização. A história é criada com os critérios numa só chamada (`POST /stories`) e as subtarefas em seguida, uma a uma; se alguma falhar, a história fica e um aviso diz quantas faltaram. Tudo isso é do front, sem endpoint novo.

O Markdown do Prumo (descrições, comentários e essas visualizações) segue o GitHub Flavored Markdown (`remark-gfm`): listas de tarefas, tabelas, texto riscado e links automáticos.

### Subtarefas

Uma história se divide em **subtarefas**, e é a subtarefa (não a história) que recebe a branch, como no Jira. Cada subtarefa é uma entidade própria: chave na mesma sequência do workspace (história `PRU-12`, subtarefa `PRU-13`), título, descrição em Markdown opcional, ordem dentro da história e status próprio (`TO_DO`, `IN_PROGRESS`, `IN_REVIEW`, `DONE`), independente das colunas do quadro. Não têm responsável nem pontos.

| Endpoint (base `/api/v1/workspaces/{id}`) | Descrição |
|---|---|
| `POST /stories/{key}/subtasks` | Cria. Com `createBranch: true` e `branchName`, cria a branch no repositório vinculado à história (a branch é criada no GitHub antes de salvar, então uma falha não deixa subtarefa órfã) |
| `GET /stories/{key}/subtasks` | Lista as subtarefas da história |
| `GET/PUT/DELETE /subtasks/{key}` | Detalhe, edição (título e descrição) e exclusão |
| `PUT /subtasks/{key}/status` | Muda o status |
| `GET /subtasks/{key}/branch-suggestion` | Sugere `feature/PRU-13-titulo` |
| `POST /subtasks/{key}/branch` | Cria a branch depois. Uma subtarefa tem no máximo uma; exige repositório vinculado à história |

No front, as subtarefas ficam no diálogo da história (status inline, branch com link e botão de copiar, PRs com o estado, e "Adicionar subtarefa" com a opção **Criar branch**) e têm página própria em `/workspaces/{id}/subtasks/{key}`. Criar uma história não cria mais branch.

### Integração com o GitHub

Cada usuário salva um **personal access token** (escopo `repo`) em `PUT /api/v1/github/token`. O token é validado no GitHub, guardado cifrado (AES-GCM) e nunca volta em nenhuma resposta nem em log. Defina a chave de cifra antes de usar:

```shell
export PRUMO_ENCRYPTION_KEY=$(openssl rand -base64 32)
```

Sem ela a API responde `503 NOT_CONFIGURED` nas rotas do GitHub; o resto do sistema funciona.

- `GET /api/v1/github/repositories`: repositórios acessíveis ao token.
- `POST /workspaces/{id}/repositories` (`OWNER`/`ADMIN`): conecta um repositório ao workspace; `GET` lista (com `connectedBy`, de quem é o token) e `DELETE /{repoId}` desconecta, apagando os vínculos dos PRs; `PUT /{repoId}/connector` passa a usar o token de quem chama, mantendo os vínculos (veja [docs/membros.md](docs/membros.md#github)); `POST /repositories/sync` força a sincronização.
- Na história: `PUT /stories/{key}/repository` (vincula o repositório, que é onde as branches das subtarefas são criadas) e `POST /stories/{key}/new-repository`. A criação de branch fica nas subtarefas (veja acima).

Como o `localhost` não recebe webhooks, os PRs são detectados por **polling** (ETag, então respostas 304 não gastam limite): um PR é associado pela chave que aparece no nome da branch ou no título. Se a chave é de uma **subtarefa**, o PR fica nela e também aparece na história; se cita só a chave da história, fica só na história. A automação é opcional e vem desligada: PR aberto leva a subtarefa para `IN_REVIEW` e PR mergeado para `DONE`. PR fechado sem merge devolve a subtarefa para `IN_PROGRESS`, mas só se ela estiver em `IN_REVIEW` e nenhum outro PR dela ainda estiver aberto (uma subtarefa já concluída ou sem PR em revisão não é mexida). PRs que citam só a história seguem a mesma regra entre as colunas *In Review*, *In Progress* e *Done*. Só vale na mudança de estado, então algo movido à mão não é puxado de volta. Com a **consolidação** ligada (`consolidateStories`, desligada por padrão), o evento que deixa todas as subtarefas em `DONE` move a história para *Done*; mover a história manualmente sempre prevalece. Erros do GitHub voltam com `code` estável (`MISSING_TOKEN`, `INVALID_TOKEN`, `RATE_LIMITED`, `NOT_FOUND`, `BRANCH_EXISTS`, `UNAVAILABLE`...) e não quebram o quadro.

| Variável | Padrão | Uso |
|---|---|---|
| `PRUMO_ENCRYPTION_KEY` | vazio | Chave AES de 32 bytes em Base64 |
| `GITHUB_POLLING_ENABLED` | `true` | Liga o polling |
| `GITHUB_POLLING_INTERVAL` | `60s` | Intervalo do polling |

Como usar pela interface:

1. Gere um token em https://github.com/settings/tokens (escopo `repo`) e salve em **Configurações** (`/settings`). Ele vale para todos os seus workspaces.
2. No workspace, abra **Repositórios** e conecte os repositórios que o time usa.
3. Na história, escolha o **Repositório** no painel lateral (ou crie um novo).
4. Ao adicionar uma subtarefa, marque **Criar branch** (o nome sugerido usa a chave da subtarefa e pode ser editado), ou crie a branch depois na própria subtarefa. Se a história não tem repositório, a opção fica desabilitada.
5. Abra o PR com a chave da subtarefa (`PRU-13`) no nome da branch ou no título. Ele aparece na subtarefa e na história em até um minuto.

### Migração para subtarefas

A migration `V11` converte os dados existentes: cada item do checklist de subtarefas vira uma subtarefa (`DONE` se estava marcado, senão `TO_DO`) com chave nova, sem colidir com as existentes; história que tinha branch ganha a subtarefa "Implementação inicial" com a branch e os PRs dessa branch (status conforme os PRs: mergeado `DONE`, aberto `IN_REVIEW`, senão `IN_PROGRESS`); os PRs de outras branches continuam na história. Nada fica órfão. O Flyway Community não tem `undo`, então o script de reversão manual está em `src/main/resources/db/undo/U11__create_story_subtasks.sql` (rode-o e remova a linha `11` de `flyway_schema_history`). A migração é coberta por `StorySubtaskMigrationIT`.

### Exclusão de histórias só para admins

Com os papéis (PRU-43), **excluir uma história passou a exigir `OWNER` ou `ADMIN`**; antes, qualquer membro podia. É a única mudança de comportamento para workspaces que já existiam: excluir uma história é irreversível e apaga junto os arquivos das evidências. Um `MEMBER` continua criando, editando e movendo histórias e excluindo subtarefas, e todo mundo mantém o papel que tinha. Detalhes em [docs/permissoes.md](docs/permissoes.md).

### Evidências

Imagens (prints) anexadas a uma história como prova do trabalho, opcionalmente ligadas a um critério de aceite. Aceita PNG, JPEG e WebP de até 10 MB; o tipo é conferido pelo conteúdo do arquivo, e PNG e JPEG são convertidos para WebP antes de salvar (PNG sem perdas), quando isso deixa o arquivo menor. Os arquivos ficam num storage plugável: por padrão o disco local (`data/evidencias/`, ou o volume `/data/evidencias` no Docker), ou um bucket S3 compatível (AWS S3, Cloudflare R2, Backblaze B2, MinIO, RustFS) com `PRUMO_STORAGE_DRIVER=s3`. O acesso é sempre conferido pelo backend; no S3, o download é uma URL assinada de poucos minutos.

- Uso, limites, configuração, Docker, backup e segurança: [docs/evidencias.md](docs/evidencias.md)
- Driver S3 passo a passo (AWS, R2, B2, RustFS local), migração do disco para o bucket, arquitetura do storage e como adicionar um driver: [docs/storage-de-evidencias.md](docs/storage-de-evidencias.md)

## Uma réplica só

A v1 foi feita para rodar com **uma única instância do backend** e uma do front. Com mais de uma, o app não funciona corretamente:

| O que assume uma instância | O que acontece com duas ou mais |
|---|---|
| Quadro ao vivo e presença, guardados na memória do backend | **As atualizações ao vivo não são compartilhadas entre instâncias:** cada uma só avisa as abas conectadas nela e conta as próprias versões do quadro, que pode recarregar sem parar. Alguém removido de um workspace pode manter a conexão aberta em outra instância até o token vencer |
| Login com GitHub e vínculo de conta, que usam a sessão HTTP em memória | O login falha quando a volta do GitHub cai em outra instância |
| Tarefas agendadas (pull requests, fotos diárias da sprint e manutenção das evidências), sem trava entre instâncias | Chamadas repetidas ao GitHub e trabalho feito em dobro |
| Evidências no disco local, o padrão | Cada instância só enxerga os arquivos que gravou; use o [driver S3](docs/evidencias.md#guardar-num-bucket-s3) ou um volume compartilhado |
| Renovação de sessão no front, agrupada na memória do processo | Renovações simultâneas em fronts diferentes usam o mesmo refresh token duas vezes, e a sessão é encerrada |

As chaves JWT e a chave de cifragem dos tokens do GitHub também precisariam ser as mesmas em todas as instâncias. O `docker-compose.yml` sobe uma instância de cada.

## Roadmap

Depois da v1:

- **Várias instâncias do backend, com o quadro ao vivo compartilhado por PostgreSQL `LISTEN/NOTIFY`**, sem um serviço novo para operar. A história está no [backlog do quadro ao vivo](docs/cowork.md#backlog-da-v2).
- Estado do login com GitHub e trava das tarefas agendadas no banco, para completar o suporte a várias instâncias.

## Integração contínua

O workflow `.github/workflows/ci.yml` roda em todo pull request e a cada push na `main`, com três jobs em paralelo:

- **Back end:** `./mvnw verify`. Roda os testes unitários, os de integração (`*IT`, com o Docker do runner) e o relatório do JaCoCo.
- **Front end:** `npm ci`, `lint`, `typecheck`, testes com cobertura e `build`. A versão do Node vem de `frontend/.nvmrc`.
- **Docker:** constrói as imagens, sobe o começo rápido (`docker-compose.quickstart.yml`) e cria uma conta pelo front.

Os jobs de back end e front end publicam um resumo da cobertura na página da execução e o relatório completo como artefato (`cobertura-back-end` e `cobertura-front-end`, guardados por 14 dias). Um push novo no mesmo PR cancela a execução anterior.

## Fitness functions

Os testes de arquitetura ficam em `src/test/java/io/github/arthursouto/prumo/architecture` e rodam no `./mvnw verify`.
O build quebrar quando alguém viola a arquitetura é intencional: é isso que mantém a estrutura certa ao longo do tempo.

Regras ativas neste projeto:

- `FF-LAY-01` (HexagonalLayersTest): Dependências só no sentido adapter/infrastructure → application → domain.
- `FF-LAY-02` (HexagonalLayersTest): Sem ciclos entre pacotes de primeiro nível.
- `FF-DOM-01` (DomainPurityTest): O domínio não depende de Spring, JPA, Hibernate, Lombok nem Jackson.
- `FF-PRT-01` (PortsTest): Tipos diretamente em port.in e port.out são interfaces.
- `FF-PRT-02` (PortsTest): Só casos de uso implementam portas de entrada.
- `FF-ADP-01` (AdaptersTest): Adapters de entrada não dependem de adapters de saída.
- `FF-ADP-02` (AdaptersTest): Controllers só em adapter.in.
- `FF-ADP-03` (AdaptersTest): Controllers falam com port.in, não com casos de uso nem repositórios.
- `FF-ADP-04` (AdaptersTest): Controllers não dependem de `Permission` nem de `WorkspaceRole`; a autorização fica nos casos de uso.
- `FF-PER-01` (PersistenceTest): @Entity só no pacote de entidades de persistência.
- `FF-PER-02` (PersistenceTest): Repositórios Spring Data só no pacote jpa de persistência.
- `FF-COD-01` (CodingRulesTest): Sem @Autowired em campo; injeção por construtor.
- `FF-COD-02` (CodingRulesTest): Domínio e aplicação não têm @Service, @Component nem @Repository.
- `FF-COD-03` (CodingRulesTest): Sem uso de System.out nem System.err.

- Para aceitar as violações que já existem e barrar só as novas, envolva a regra com `FreezingArchRule.freeze(...)`.
- Para desligar um grupo de regras, remova a classe de teste correspondente.

## Contribuir e segurança

- [CONTRIBUTING.md](CONTRIBUTING.md): ambiente, arquitetura, convenções e o que rodar antes de um pull request.
- [SECURITY.md](SECURITY.md): como relatar uma vulnerabilidade em privado e o que trocar antes de expor uma instância.

## Licença

Este projeto é distribuído sob a [licença MIT](LICENSE).
