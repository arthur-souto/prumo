# Tokens de acesso pessoais

Um token pessoal deixa um script ou um agente de IA, como o Claude Code, usar a API no lugar de uma pessoa, sem a senha dela. Não confunda com o token do GitHub, que serve para o Prumo acessar repositórios.

## Criar e revogar

Em **Configurações** (`/settings`), no cartão **Tokens de acesso pessoais**:

- Informe um nome (até 80 caracteres), o escopo e a validade: 30 dias, 90 dias ou sem validade. Pela API, a validade vai de 1 a 365 dias, ou fica vazia.
- O token começa com `prumo_pat_` e **aparece uma única vez**. O banco guarda só o hash SHA-256 e os 4 últimos caracteres, que servem para reconhecê-lo na lista.
- A lista mostra a criação, o último uso (atualizado no máximo uma vez por minuto), a validade e se foi revogado.
- **Revogar** vale a partir da requisição seguinte.
- Cada pessoa tem até 20 tokens ativos. Revogados e vencidos não contam.
- **Trocar a senha encerra as sessões, mas não revoga os tokens.** Se suspeitar de vazamento, revogue.

## Usar

Envie o token no cabeçalho `Authorization`, direto para o backend:

```shell
curl -H "Authorization: Bearer $PRUMO_TOKEN" http://localhost:8080/api/v1/workspaces
```

O endereço acima é o do [desenvolvimento](guia-de-desenvolvimento.md). O [app no Docker](guia-do-app.md) não publica a porta do backend: ali o front repassa apenas o [servidor MCP](mcp.md), em `http://localhost:7300/mcp`, e a API REST continua sem acesso por fora.

## O que um token alcança

O token age como a pessoa que o criou, e o escopo só restringe: nunca amplia o [papel](permissoes.md) dela no workspace.

| Escopo | Nos workspaces |
|---|---|
| `READ` (Só leitura) | Só as ações de leitura. Qualquer escrita é recusada com 403, inclusive criar um workspace ou sair de um |
| `WRITE` (Leitura e escrita) | O que o papel da pessoa permite em cada workspace, inclusive excluir o workspace se ela for a dona |

O papel é lido a cada requisição: quem é removido ou rebaixado perde o acesso também pelos tokens.

### Escrita pelo servidor MCP

No [servidor MCP](mcp.md#escrita), as ferramentas que alteram o quadro (criar história, mudar o título, mover história, marcar critério, mudar o status de subtarefa, criar subtarefa e comentar) seguem a mesma regra: um token `READ` recebe um erro curto citando `WRITE` e nada muda, e um token `WRITE` faz o que o papel da pessoa permite, nada além. Tudo fica registrado como feito por um **agente**, em nome do dono do token, no histórico e no quadro. Nenhuma dessas ferramentas apaga dados nem chama o GitHub.

Rotas da conta só aceitam a sessão do navegador, com qualquer escopo (403 para tokens):

- `/api/v1/users/**`: perfil, senha, foto, vínculos de login e os próprios tokens (um token não cria outro);
- `/api/v1/github/**`: token e conexão do GitHub;
- `/api/v1/invites/**`: aceite de convites.

### GitHub: o token pessoal não o lê, mas pode usá-lo

O bloqueio de `/api/v1/github/**` impede um token pessoal de ver, trocar ou remover o seu token do GitHub. Não impede o **uso indireto** dele: as rotas de workspace continuam abertas, e um token `WRITE`, dentro do que o seu papel permite, faz o Prumo agir no GitHub em seu nome:

| Ação | Permissão no workspace |
|---|---|
| Criar branch de uma subtarefa | `EDIT_STORIES` |
| Sincronizar os pull requests | `EDIT_STORIES` |
| Criar um repositório no GitHub a partir de uma história | `MANAGE_WORKSPACE` |
| Conectar um repositório ao workspace, ou assumir a conexão | `MANAGE_WORKSPACE` |

Um token `READ` não faz nenhuma dessas ações. Se uma ferramenta não precisa escrever, use `READ`.

## API

Todas exigem a sessão do navegador (o `access_token` do login).

| Endpoint | Descrição |
|---|---|
| `POST /api/v1/users/me/tokens` | Recebe `name`, `scope` (`READ` ou `WRITE`) e `expiresInDays` (opcional). 201 com `token`, mostrado só aqui, e `details`. 400 para campos inválidos; 422 no limite de 20 ativos |
| `GET /api/v1/users/me/tokens` | Lista os tokens, do mais novo ao mais antigo, sem o segredo |
| `DELETE /api/v1/users/me/tokens/{id}` | Revoga. 204; 404 se o token não é seu |

Um token desconhecido, vencido ou revogado recebe 401, sempre com a mesma resposta.

## Cuidados

- Prefira `READ` e uma validade curta. Use `WRITE` só para o agente que deve atualizar o quadro, e lembre que ele pode ser enganado por instruções escondidas em descrições e comentários ([segurança do MCP](mcp.md#segurança)).
- Um token por ferramenta, para revogar só o que for preciso.
- Guarde-o em variável de ambiente ou cofre, nunca no código nem no repositório.
