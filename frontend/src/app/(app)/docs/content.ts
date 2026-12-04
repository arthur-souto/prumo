import type { Locale } from "@/i18n/core";

export type TopicId = "inicio" | "historias" | "markdown" | "github" | "sprints" | "evidencias" | "equipe" | "conta" | "tokens" | "mcp";

export type Topic = { id: TopicId; title: string; body: string };

const pt: Topic[] = [
  {
    id: "inicio",
    title: "Primeiros passos",
    body: `Um **workspace** reúne os projetos e as pessoas de um time. Quem cria um workspace vira o dono dele.

- Clique em **Criar workspace** na tela inicial.
- Cada card mostra o progresso, os membros e a data de criação. Clique nele para abrir o quadro.
- Uma história conta como concluída quando está na coluna de concluído do quadro.
- A tecla \`/\` leva o cursor para a busca do topo.`,
  },
  {
    id: "historias",
    title: "Quadro e histórias",
    body: `O quadro começa com quatro colunas, e donos e admins podem mudar a estrutura.

- Arraste os cards para mudar a coluna ou a ordem.
- Filtre por sprint, prioridade, label e responsável.
- Dentro da história ficam a descrição em Markdown, os critérios de aceite, as subtarefas, os comentários e o histórico.
- Se duas pessoas editam a mesma história, o que não conflita é mesclado. Quando as duas mudam o mesmo campo, a tela mostra as diferenças para você decidir.`,
  },
  {
    id: "markdown",
    title: "Histórias em Markdown",
    body: `- **Copiar como Markdown**, dentro da história, copia campos, descrição, critérios e subtarefas.
- **Ver como Markdown** mostra o mesmo texto renderizado ou como código.
- Em **Criar história**, a aba **Markdown** cria a história com critérios e subtarefas a partir de um texto.

\`\`\`markdown
# Título da história

- **Prioridade:** Média
- **Pontos:** 3

## Descrição

O que precisa ser feito.

## Critérios de aceite

- [ ] Primeiro critério

## Subtarefas

- [ ] Primeira subtarefa
\`\`\``,
  },
  {
    id: "github",
    title: "Subtarefas e GitHub",
    body: `1. Salve seu token de acesso do GitHub (escopo \`repo\`) em **Configurações**.
2. Um dono ou admin conecta o repositório na aba **Repositórios** do workspace.
3. Vincule o repositório à história.
4. Em cada subtarefa, use **Criar branch**. Cada subtarefa tem no máximo uma.

Os pull requests são encontrados pela chave no nome da branch ou no título. Com a automação ligada nas configurações do quadro, eles movem a subtarefa conforme são abertos, mergeados ou fechados.`,
  },
  {
    id: "sprints",
    title: "Sprints",
    body: `- Donos e admins criam, iniciam e encerram sprints. Só uma fica ativa por vez.
- Quem trabalha nas histórias pode planejá-las nas sprints.
- Ao encerrar, as histórias que não estão concluídas voltam para o backlog.
- O relatório mostra o burndown, a entrega e os pontos. A velocity compara as sprints.`,
  },
  {
    id: "evidencias",
    title: "Evidências",
    body: `Evidências são imagens que mostram que o trabalho foi feito.

- Dentro da história, clique em **Adicionar imagens**, arraste arquivos ou cole um print.
- Abra a imagem para ligá-la a um critério de aceite ou baixá-la.
- Quem enviou, donos e admins podem remover.`,
  },
  {
    id: "equipe",
    title: "Equipe, convites e papéis",
    body: `Na aba **Membros**, donos e admins geram links de convite no cartão **Convites**. O link vale uma vez, expira em 7 dias por padrão e só aparece na hora em que é gerado.

| Papel | O que pode fazer |
|---|---|
| Dono | Tudo, inclusive excluir o workspace |
| Admin | Tudo, menos excluir o workspace |
| Membro | Lê, comenta e trabalha nas histórias, sem excluí-las |
| Leitor | Só lê |`,
  },
  {
    id: "conta",
    title: "Sua conta",
    body: `Em **Configurações** você troca nome, foto e senha e salva o token do GitHub.

- A foto pode ser PNG, JPEG ou WebP, com até 2 MB.
- Trocar a senha encerra todas as sessões, inclusive a atual.`,
  },
  {
    id: "tokens",
    title: "Tokens de acesso pessoais",
    body: `Um token pessoal deixa um script ou um agente de IA, como o Claude Code, usar a API do Prumo no seu lugar. Ele não é o token do GitHub.

1. Em **Configurações**, no cartão **Tokens de acesso pessoais**, dê um nome, escolha o escopo e a validade (30 dias, 90 dias ou sem validade) e clique em **Criar token**.
2. Copie o token na hora: ele não é mostrado de novo.
3. Envie-o no cabeçalho \`Authorization: Bearer <token>\`.

| Escopo | O que pode fazer nos workspaces |
|---|---|
| Só leitura | Ler o que o seu papel permite ver |
| Leitura e escrita | O que o seu papel permite em cada workspace |

- O escopo só restringe: um token nunca pode mais do que você.
- Tokens não acessam o que é da conta: perfil, senha, outros tokens, token do GitHub e aceite de convites.
- **Revogar** vale a partir da requisição seguinte. Trocar a senha não revoga tokens.
- Cada pessoa pode ter até 20 tokens ativos.
- Quem tem o token age como você. Não o coloque no código nem em um repositório.
- Agentes de IA conectam pelo servidor MCP, somente leitura, no endereço do app seguido de \`/mcp\`.
- A API REST é a do backend (\`http://localhost:8080\` no desenvolvimento). O app instalado com o Docker não a expõe.`,
  },
  {
    id: "mcp",
    title: "Agentes de IA (MCP)",
    body: `Um agente de IA, como o Claude Code ou o Cursor, pode ler o Prumo pelo **MCP**: workspaces, quadro, histórias, critérios de aceite e a branch de cada subtarefa. O acesso é somente leitura.

1. Em **Configurações**, crie um token **Só leitura**.
2. Registre o servidor no agente, no endereço do app seguido de \`/mcp\` (os exemplos usam \`http://localhost:7300/mcp\`).

Escolha o seu cliente. Antes, guarde o token numa variável de ambiente: \`export PRUMO_TOKEN=prumo_pat_...\`

**Claude Code**

\`\`\`shell
claude mcp add --transport http prumo http://localhost:7300/mcp \
  --header "Authorization: Bearer $PRUMO_TOKEN"
\`\`\`

**Codex**, em \`~/.codex/config.toml\` (informe o nome da variável, não o token):

\`\`\`toml
[mcp_servers.prumo]
url = "http://localhost:7300/mcp"
bearer_token_env_var = "PRUMO_TOKEN"
\`\`\`

**GitHub Copilot no VS Code**, em \`~/.copilot/mcp-config.json\`:

\`\`\`json
{
  "mcpServers": {
    "prumo": {
      "type": "http",
      "url": "http://localhost:7300/mcp",
      "headers": { "Authorization": "Bearer \${PRUMO_TOKEN}" },
      "tools": ["*"]
    }
  }
}
\`\`\`

**Gemini CLI** (grava o token em \`~/.gemini/settings.json\`):

\`\`\`shell
gemini mcp add --scope user --transport http \
  --header "Authorization: Bearer $PRUMO_TOKEN" prumo http://localhost:7300/mcp
\`\`\`

**Claude Desktop**, em \`claude_desktop_config.json\`, pela ponte \`mcp-remote\` (pacote de terceiros que precisa do Node; o token fica em texto no arquivo):

\`\`\`json
{
  "mcpServers": {
    "prumo": {
      "command": "npx",
      "args": ["-y", "mcp-remote", "http://localhost:7300/mcp", "--header", "Authorization:\${AUTH_HEADER}"],
      "env": { "AUTH_HEADER": "Bearer prumo_pat_..." }
    }
  }
}
\`\`\`

**Cursor e outros:** use um cliente com Streamable HTTP, a mesma URL e o cabeçalho \`Authorization: Bearer <token>\`.

Abra uma sessão nova do agente e confira se o \`prumo\` aparece com 5 ferramentas.

Depois é só pedir, por exemplo: "liste meus workspaces do Prumo" ou "leia a história PRU-12 e liste os critérios de aceite".

| Ferramenta | Para quê |
|---|---|
| \`list_workspaces\` | Seus workspaces |
| \`get_board\` | Colunas e histórias do quadro |
| \`search_stories\` | Buscar histórias |
| \`get_story\` | Descrição, critérios, subtarefas e pull requests |
| \`suggest_branch\` | Nome da branch de uma subtarefa |

![Aba Agentes de IA, com o Claude Code ligado ao servidor MCP no centro do diagrama](/docs/mcp-agentes.png)

![Resposta do Claude Code ao ler uma história pelo MCP: coluna, prioridade, descrição, critérios de aceite e a tabela de subtarefas com status](/docs/mcp-leitura-historia.png)

- A aba **Agentes de IA**, no menu lateral, mostra as ferramentas e quais agentes se conectaram.
- O agente vê só o que você vê, com o seu papel.
- Revogar o token corta o acesso na próxima chamada.`,
  },
];

const en: Topic[] = [
  {
    id: "inicio",
    title: "Getting started",
    body: `A **workspace** keeps the projects and people of a team together. Whoever creates it becomes its owner.

- Click **Create workspace** on the home page.
- Each card shows progress, members and creation date. Click it to open the board.
- A story counts as done when it is in the done column of the board.
- Press \`/\` to jump to the search at the top.`,
  },
  {
    id: "historias",
    title: "Board and stories",
    body: `The board starts with four columns, and owners and admins can change its structure.

- Drag cards to change their column or order.
- Filter by sprint, priority, label and assignee.
- A story holds its Markdown description, acceptance criteria, subtasks, comments and history.
- When two people edit the same story, changes that do not conflict are merged. When both change the same field, you see the differences and decide.`,
  },
  {
    id: "markdown",
    title: "Stories in Markdown",
    body: `- **Copy as Markdown**, inside a story, copies fields, description, criteria and subtasks.
- **View as Markdown** shows the same text rendered or as code.
- In **Create story**, the **Markdown** tab creates a story with criteria and subtasks from text. Field and section names work in English or Portuguese.

\`\`\`markdown
# Story title

- **Priority:** Medium
- **Points:** 3

## Description

What needs to be done.

## Acceptance criteria

- [ ] First criterion

## Subtasks

- [ ] First subtask
\`\`\``,
  },
  {
    id: "github",
    title: "Subtasks and GitHub",
    body: `1. Save your GitHub access token (\`repo\` scope) in **Settings**.
2. An owner or admin connects the repository in the **Repositories** tab of the workspace.
3. Link the repository to the story.
4. On each subtask, use **Create branch**. A subtask has at most one.

Pull requests are found by the key in the branch name or title. With automation turned on in the board settings, they move the subtask as they are opened, merged or closed.`,
  },
  {
    id: "sprints",
    title: "Sprints",
    body: `- Owners and admins create, start and close sprints. Only one is active at a time.
- Anyone who works on stories can plan them into sprints.
- Closing a sprint returns unfinished stories to the backlog.
- The report shows burndown, delivery and points. Velocity compares sprints.`,
  },
  {
    id: "evidencias",
    title: "Evidence",
    body: `Evidence is an image showing that the work was done.

- Inside a story, add images, drag files or paste a screenshot.
- Open an image to link it to an acceptance criterion or download it.
- The uploader, owners and admins can remove it.`,
  },
  {
    id: "equipe",
    title: "Team, invites and roles",
    body: `In the **Members** tab, owners and admins create invite links. A link works once, expires in 7 days by default and is only shown when it is created.

| Role | What they can do |
|---|---|
| Owner | Everything, including deleting the workspace |
| Admin | Everything except deleting the workspace |
| Member | Reads, comments and works on stories, without deleting them |
| Viewer | Reads only |`,
  },
  {
    id: "conta",
    title: "Your account",
    body: `In **Settings** you change your name, picture and password, and save your GitHub token.

- Pictures can be PNG, JPEG or WebP, up to 2 MB.
- Changing the password ends every session, including the current one.`,
  },
  {
    id: "tokens",
    title: "Personal access tokens",
    body: `A personal token lets a script or an AI agent, such as Claude Code, use the Prumo API on your behalf. It is not the GitHub token.

1. In **Settings**, on the **Personal access tokens** card, give it a name, pick the scope and the expiration (30 days, 90 days or none) and click **Create token**.
2. Copy the token right away: it is not shown again.
3. Send it in the \`Authorization: Bearer <token>\` header.

| Scope | What it can do in workspaces |
|---|---|
| Read only | Read what your role lets you see |
| Read and write | What your role allows in each workspace |

- The scope only narrows: a token can never do more than you.
- Tokens cannot reach your account: profile, password, other tokens, the GitHub token and accepting invites.
- **Revoke** takes effect on the next request. Changing your password does not revoke tokens.
- Each person can have up to 20 active tokens.
- Whoever holds the token acts as you. Keep it out of code and repositories.
- AI agents connect through the read-only MCP server, at the app's address followed by \`/mcp\`.
- The REST API is the back end's (\`http://localhost:8080\` in development). The Docker install does not expose it.`,
  },
  {
    id: "mcp",
    title: "AI agents (MCP)",
    body: `An AI agent, such as Claude Code or Cursor, can read Prumo through **MCP**: workspaces, board, stories, acceptance criteria and each subtask's branch. Access is read-only.

1. In **Settings**, create a **Read only** token.
2. Register the server in the agent, at the app's address followed by \`/mcp\` (the examples use \`http://localhost:7300/mcp\`).

Pick your client. First, keep the token in an environment variable: \`export PRUMO_TOKEN=prumo_pat_...\`

**Claude Code**

\`\`\`shell
claude mcp add --transport http prumo http://localhost:7300/mcp \
  --header "Authorization: Bearer $PRUMO_TOKEN"
\`\`\`

**Codex**, in \`~/.codex/config.toml\` (give the variable name, not the token):

\`\`\`toml
[mcp_servers.prumo]
url = "http://localhost:7300/mcp"
bearer_token_env_var = "PRUMO_TOKEN"
\`\`\`

**GitHub Copilot in VS Code**, in \`~/.copilot/mcp-config.json\`:

\`\`\`json
{
  "mcpServers": {
    "prumo": {
      "type": "http",
      "url": "http://localhost:7300/mcp",
      "headers": { "Authorization": "Bearer \${PRUMO_TOKEN}" },
      "tools": ["*"]
    }
  }
}
\`\`\`

**Gemini CLI** (stores the token in \`~/.gemini/settings.json\`):

\`\`\`shell
gemini mcp add --scope user --transport http \
  --header "Authorization: Bearer $PRUMO_TOKEN" prumo http://localhost:7300/mcp
\`\`\`

**Claude Desktop**, in \`claude_desktop_config.json\`, through the \`mcp-remote\` bridge (a third-party package that needs Node; the token sits in plain text in the file):

\`\`\`json
{
  "mcpServers": {
    "prumo": {
      "command": "npx",
      "args": ["-y", "mcp-remote", "http://localhost:7300/mcp", "--header", "Authorization:\${AUTH_HEADER}"],
      "env": { "AUTH_HEADER": "Bearer prumo_pat_..." }
    }
  }
}
\`\`\`

**Cursor and others:** use a client with Streamable HTTP, the same URL and the \`Authorization: Bearer <token>\` header.

Open a new agent session and check that \`prumo\` shows up with 5 tools.

Then just ask, for example: "list my Prumo workspaces" or "read story PRU-12 and list its acceptance criteria".

| Tool | What for |
|---|---|
| \`list_workspaces\` | Your workspaces |
| \`get_board\` | The board's columns and stories |
| \`search_stories\` | Searching stories |
| \`get_story\` | Description, criteria, subtasks and pull requests |
| \`suggest_branch\` | A subtask's branch name |

![The AI agents tab, with Claude Code linked to the MCP server at the centre of the diagram](/docs/mcp-agentes.png)

![Claude Code's answer after reading a story through MCP: column, priority, description, acceptance criteria and the subtasks table](/docs/mcp-leitura-historia.png)

- The **AI agents** tab, in the sidebar, shows the tools and which agents connected.
- The agent only sees what you see, with your role.
- Revoking the token cuts access on the next call.`,
  },
];

export const topics: Record<Locale, Topic[]> = { pt, en };
