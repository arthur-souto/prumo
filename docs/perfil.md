# Perfil, fotos e papéis

Cada pessoa edita o próprio perfil em **Configurações** (`/settings`). Donos e admins também trocam a foto do workspace, e todo membro vê quem está no workspace e o que cada papel pode fazer.

## Perfil

Em **Configurações → Perfil**:

- **Foto:** envie um PNG, JPEG ou WebP de até 2 MB, ou remova a atual para voltar às iniciais. A foto aparece no menu do topo, nos cards do quadro, no histórico das histórias e subtarefas, nos comentários, nas evidências, na lista de membros e em todo lugar que mostra a pessoa.
- **Nome:** é o nome que os outros membros veem. Tem de 1 a 150 caracteres; espaços nas pontas são removidos.
- **E-mail:** aparece só para leitura. Ele identifica a conta (login, convites com e-mail, vínculo com o GitHub), por isso não pode ser trocado aqui.

Quem entrou com o GitHub começa com a foto do GitHub. Enviar uma foto a substitui; remover volta às iniciais.

<p align="center">
  <img src="imagens/historico-com-fotos.png" alt="Histórico de atividade de uma história, com a foto de cada pessoa ao lado de cada mudança e o ícone do GitHub nas mudanças automáticas" width="100%">
</p>
<p align="center"><sub><b>Histórico</b>: cada mudança mostra a foto de quem a fez; as do GitHub ficam com o ícone de robô.</sub></p>

## Senha

Em **Configurações → Senha**, informe a senha atual e a nova (de 8 a 72 caracteres, digitada duas vezes).

- Senha atual errada: o campo avisa e nada muda.
- Deu certo: **todas as sessões da conta são encerradas**, inclusive a atual, e você volta para o login. Assim uma sessão roubada não sobrevive à troca.
- Conta que só entra com o GitHub não tem senha, e o card explica isso.

## Tokens de acesso pessoais

Em **Configurações → Tokens de acesso pessoais** você cria tokens para scripts e agentes de IA (Claude Code, Cursor).

1. Dê um nome, escolha o escopo (**Só leitura** ou **Leitura e escrita**) e a validade.
2. Copie o token na hora: ele começa com `prumo_pat_` e não aparece de novo.
3. Use no cabeçalho `Authorization`:

   ```shell
   curl -H "Authorization: Bearer prumo_pat_..." http://localhost:8080/api/v1/workspaces
   ```

No ambiente de desenvolvimento (`docker-compose.yml`) a API fica em `localhost:8080`. No quickstart só a porta 7300 do front é exposta: agentes conectam pelo [servidor MCP](mcp.md), em `http://localhost:7300/mcp`, e a API REST não fica acessível por fora.

Revogar um token tem efeito já na próxima requisição. Um token não acessa as rotas da conta (perfil, senha, tokens, GitHub, convites). Os detalhes estão em [tokens.md](tokens.md).

## Foto do workspace

Em **Configurações do workspace → Configurações**, donos e admins enviam ou removem a foto, com as mesmas regras da foto de perfil. Ela aparece na lista de workspaces e no seletor da barra lateral. Um `MEMBER` recebe 403 se tentar pela API, e o controle nem aparece para ele.

## Seu papel e os membros

O papel aparece em três lugares:

- na lista de workspaces (`/`);
- no seletor da barra lateral, abaixo do nome do workspace ("Workspace · Membro");
- na tabela da aba **Membros** do workspace (`/workspaces/{id}/members`), visível para todos os membros, com o e-mail e a data de entrada de cada um. Remover pessoas e sair do workspace estão em [membros.md](membros.md).

O card **O que cada papel pode fazer** explica cada papel e destaca o seu:

| Papel | O que pode fazer |
|---|---|
| `OWNER` | Tudo no workspace, inclusive excluí-lo. Existe um único dono. |
| `ADMIN` | Gerencia o workspace: configurações, foto, colunas, sprints, repositórios do GitHub e convites. Não exclui o workspace. |
| `MEMBER` | Trabalha no quadro: cria, edita e move histórias e subtarefas, comenta, envia evidências e cria branches. Não muda configurações, sprints nem convites. |

As permissões são sempre checadas no servidor; a interface só esconde o que o papel não permite. Ainda não há como mudar o papel de quem já entrou.

<p align="center">
  <img src="imagens/membros-e-papeis.png" alt="Card Membros com duas pessoas, uma Dono e outra Membro, cada uma com sua foto, e a lista do que cada papel pode fazer com o papel Dono destacado como Seu papel" width="100%">
</p>
<p align="center"><sub><b>Membros</b>: quem está no workspace, com foto e papel, e o que cada papel pode fazer.</sub></p>

## API

| Endpoint | Descrição |
|---|---|
| `GET /api/v1/users/me` | A conta logada. Inclui `avatarUrl` e `hasPassword` (falso para quem só entra com o GitHub) |
| `PUT /api/v1/users/me` | Troca o nome (`name`). 400 se vazio ou com mais de 150 caracteres |
| `PUT /api/v1/users/me/password` | `currentPassword` e `newPassword`. 204 e encerra todas as sessões; 400 com erro no campo `currentPassword` se a senha atual estiver errada; 422 para conta só do GitHub |
| `POST /api/v1/users/me/avatar` | Multipart com o campo `file`. Devolve o usuário com o novo `avatarUrl`. 413 (`TOO_LARGE`) acima de 2 MB, 415 (`UNSUPPORTED_TYPE`) se não for PNG, JPEG ou WebP |
| `DELETE /api/v1/users/me/avatar` | Remove a foto |
| `POST /api/v1/workspaces/{id}/avatar` | Foto do workspace, mesmas regras. `OWNER` e `ADMIN`; `MEMBER` recebe 403 |
| `DELETE /api/v1/workspaces/{id}/avatar` | Remove a foto do workspace. `OWNER` e `ADMIN` |
| `GET /api/v1/avatars/{id}` | A imagem, para qualquer pessoa logada. Sem login: 401 |

`GET /api/v1/workspaces` e `GET /api/v1/workspaces/{id}` passam a trazer `avatarUrl`.

## Como as fotos são guardadas

- O tipo é checado pelos primeiros bytes do arquivo, não pelo nome nem pelo tipo declarado, e o limite de 2 MB é aplicado durante a leitura. É o mesmo cuidado das [evidências](evidencias.md).
- A imagem é convertida para WebP quando isso a deixa menor.
- As fotos ficam no próprio banco, na tabela `avatars` (migration `V22`), e vão junto com o backup dele. São pequenas, e assim não se misturam com os arquivos de evidência nem com a limpeza de órfãos deles.
- Cada envio gera um id novo e aleatório, e o `avatarUrl` vira `/api/v1/avatars/{id}`. A foto anterior é apagada na hora. Como uma foto nunca muda, ela é servida com cache longo (`private, immutable`).
- O front responde no mesmo caminho (`/api/v1/avatars/{id}`) e repassa a imagem com o token da sessão, então o `<img>` funciona sem expor o token à página.
- Excluir um workspace apaga a foto dele.
