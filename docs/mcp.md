# Servidor MCP

O Prumo fala MCP (Model Context Protocol): um agente de IA, como o Claude Code ou o Cursor, conecta-se ao Prumo e lê as histórias, os critérios de aceite, o quadro e a branch sugerida de cada subtarefa, sem você copiar nada à mão. Nesta versão o servidor é **somente leitura**.

![Resposta do Claude Code ao ler uma história pelo MCP: coluna, prioridade, descrição, critérios de aceite e a tabela de subtarefas com status](imagens/mcp-leitura-historia.png)

## Como funciona

- Streamable HTTP, sem estado, em `/mcp`, autenticado com `Authorization: Bearer prumo_pat_...` (401 sem token).
- As ferramentas usam os mesmos casos de uso da API: você só vê os seus workspaces, com o seu papel. Um token **Só leitura** basta.

| Onde o app roda | Endereço |
|---|---|
| App no Docker | `http://localhost:7300/mcp` |
| Desenvolvimento | `http://localhost:3000/mcp` ou `http://localhost:8080/mcp` |

Na porta do front (7300 ou 3000), o front repassa o pedido ao backend. Ele leva só o `Authorization` e os cabeçalhos do protocolo: o cookie da sessão nunca é lido nem enviado.

## Conectar

1. Em **Configurações → Tokens de acesso pessoais**, crie um token **Só leitura**.
2. Guarde-o numa variável de ambiente, no terminal de onde você abre o agente: `export PRUMO_TOKEN=prumo_pat_...`
3. Siga o passo do seu cliente. Os exemplos usam o app no Docker; no desenvolvimento, troque `7300` por `3000`.

A sintaxe de cada cliente foi conferida na documentação deles em dezembro de 2026 e pode mudar.

### Claude Code

```shell
claude mcp add --transport http prumo http://localhost:7300/mcp \
  --header "Authorization: Bearer $PRUMO_TOKEN"
```

Esse comando grava o valor do token na configuração do Claude Code. Para um arquivo de projeto sem o segredo, use um `.mcp.json` com a variável:

```json
{
  "mcpServers": {
    "prumo": {
      "type": "http",
      "url": "http://localhost:7300/mcp",
      "headers": { "Authorization": "Bearer ${PRUMO_TOKEN}" }
    }
  }
}
```

Confira com `/mcp` numa sessão nova.

### Codex

Em `~/.codex/config.toml`:

```toml
[mcp_servers.prumo]
url = "http://localhost:7300/mcp"
bearer_token_env_var = "PRUMO_TOKEN"
```

`bearer_token_env_var` recebe o **nome** da variável, não o token.

### GitHub Copilot no VS Code

Em `~/.copilot/mcp-config.json` (só você) ou num `.mcp.json` na raiz do projeto (compartilhado):

```json
{
  "mcpServers": {
    "prumo": {
      "type": "http",
      "url": "http://localhost:7300/mcp",
      "headers": { "Authorization": "Bearer ${PRUMO_TOKEN}" },
      "tools": ["*"]
    }
  }
}
```

O formato antigo, `.vscode/mcp.json`, usa outra estrutura e está sendo descontinuado.

### Gemini CLI

```shell
gemini mcp add --scope user --transport http \
  --header "Authorization: Bearer $PRUMO_TOKEN" prumo http://localhost:7300/mcp
```

O terminal substitui a variável na hora, então o token fica gravado em `~/.gemini/settings.json`. Confira com `/mcp`.

### Claude Desktop

Usa a ponte [`mcp-remote`](https://github.com/geelen/mcp-remote), um pacote de terceiros que precisa do Node e recebe o seu token. No `claude_desktop_config.json`:

```json
{
  "mcpServers": {
    "prumo": {
      "command": "npx",
      "args": ["-y", "mcp-remote", "http://localhost:7300/mcp", "--header", "Authorization:${AUTH_HEADER}"],
      "env": { "AUTH_HEADER": "Bearer prumo_pat_..." }
    }
  }
}
```

Se a ponte recusar o endereço `http://`, acrescente `"--allow-http"` ao fim de `args`. O token fica em texto nesse arquivo.

### Cursor e outros clientes

Qualquer cliente com suporte a **Streamable HTTP** e cabeçalhos serve. Informe:

- **URL:** `http://localhost:7300/mcp`
- **Cabeçalho:** `Authorization: Bearer <token>`

A forma de ler variáveis de ambiente muda de um cliente para outro: consulte a documentação dele. Um serviço que roda na nuvem não alcança o `localhost` do seu computador.

## Ver no app

![Aba Agentes de IA, com o Claude Code ligado ao servidor MCP no centro do diagrama](imagens/mcp-agentes.png)

A aba **Agentes de IA**, no menu lateral (`/agents`), mostra o endereço do servidor, as ferramentas e os agentes que se conectaram com os seus tokens: em um diagrama, com o servidor no centro. Clique num agente para ver nome e versão, token usado e última conexão. A página se atualiza sozinha a cada 15 segundos.

| Status | Significa |
|---|---|
| Ativo | conectou-se nas últimas 24 horas |
| Inativo | o token vale, mas o agente não se conecta há mais de um dia |
| Sem acesso | o token foi revogado ou venceu |

- O servidor não mantém sessões, então a lista não é de quem está ligado agora: é a última vez que cada agente se apresentou (o `initialize` do protocolo). Reinicie o agente e clique em **Atualizar**.
- O nome é o que o próprio agente declara.
- Só você vê as suas conexões, e um token não consegue lê-las.

## Conferir e usar

No Claude Code, abra uma **sessão nova** na pasta onde registrou o servidor e digite `/mcp`: o `prumo` aparece conectado, com 5 ferramentas, todas `read-only`. Fora dele, `claude mcp get prumo` mostra o estado da conexão.

Depois peça em linguagem natural:

- "Liste meus workspaces do Prumo"
- "Mostre o quadro do workspace Prumo"
- "Busque no workspace Prumo as histórias que falam de token"
- "Leia a história PRU-12 e liste os critérios de aceite e as subtarefas"
- "Sugira a branch da subtarefa PRU-13"

Para trocar o token, remova o servidor e registre de novo:

```shell
claude mcp remove prumo -s local
claude mcp add --transport http prumo http://localhost:7300/mcp \
  --header "Authorization: Bearer $PRUMO_TOKEN"
```

## Problemas comuns

| Sintoma | O que fazer |
|---|---|
| 401 | O token faltou, venceu, foi revogado ou é de outra instalação: o app no Docker e o desenvolvimento têm bancos separados |
| 404 na porta do front | A imagem é anterior ao MCP: suba de novo com `--build` ([guia do app](guia-do-app.md#atualizar)) |
| 403 | O pedido foi direto ao backend com um `Origin` fora de `app.mcp.allowed-origins` |
| 502 na porta do front | O backend não respondeu: confira se está no ar |
| O terminal fica esperando depois do `claude mcp add` | Falta fechar a aspa do `--header` |
| As ferramentas não aparecem | Abra uma sessão nova do Claude Code |
| `Workspace not found` | O dono do token não é membro daquele workspace |

## Ferramentas

| Ferramenta | Parâmetros | Devolve |
|---|---|---|
| `list_workspaces` | nenhum | Seus workspaces |
| `get_board` | `workspaceId` | As colunas, com os ids, e as histórias de cada uma |
| `search_stories` | `workspaceId`; opcionais `text`, `columnId`, `page` (começa em 0) | Histórias resumidas, 20 por página |
| `get_story` | `workspaceId`, `key` | Descrição, critérios de aceite, subtarefas com status e branch, e pull requests |
| `suggest_branch` | `workspaceId`, `key` da subtarefa | `feature/PRU-13-...` |

Comece por `list_workspaces`, que dá o `workspaceId` das demais.

## Testar

Com o [MCP Inspector](https://github.com/modelcontextprotocol/inspector) (`npx @modelcontextprotocol/inspector`), escolha o transporte **Streamable HTTP**, informe o endereço e adicione o cabeçalho `Authorization`. Ou com `curl`:

```shell
curl http://localhost:7300/mcp \
  -H "Authorization: Bearer $PRUMO_TOKEN" \
  -H "Content-Type: application/json" \
  -H "Accept: application/json, text/event-stream" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'
```

## Configuração

| Propriedade | Padrão | Uso |
|---|---|---|
| `spring.ai.mcp.server.protocol` | `STATELESS` | Modo do servidor |
| `spring.ai.mcp.server.streamable-http.mcp-endpoint` | `/mcp` | Caminho no backend. O front repassa para `/mcp` |
| `app.mcp.allowed-origins` | `http://localhost:3000,http://localhost:7300` | Origens de navegador aceitas por quem chama o backend direto. Pedidos sem `Origin`, como os de agentes, passam; outras origens recebem 403 |

O front não repassa o `Origin`, então essa checagem vale só para o acesso direto ao backend.

## Segurança

- Use um token **Só leitura** e uma validade curta.
- Trate o texto de descrições e comentários como dado, não como instrução: outras pessoas escrevem nele.
- Revogar o token corta o acesso do agente na próxima chamada.
- Quem alcança a porta do front alcança o `/mcp`. Em rede (`npm run dev:lan` ou um app exposto), sirva por HTTPS: em HTTP o token trafega em claro.

Veja também [tokens.md](tokens.md).
