# Papéis e permissões

Cada pessoa tem um papel em cada workspace de que participa. O papel decide o que ela pode fazer ali. Quem decide é sempre o servidor: a tela só esconde o que o servidor recusaria.

## Os papéis

| Papel | Na tela | Em resumo |
|---|---|---|
| `OWNER` | Dono | Tudo, inclusive excluir o workspace. Existe um só, quem criou o workspace |
| `ADMIN` | Admin | Tudo, menos excluir o workspace |
| `MEMBER` | Membro | Lê, comenta e trabalha nas histórias. Não exclui histórias nem gerencia nada |
| `VIEWER` | Leitor | Só lê |

"Admin", no texto do Prumo e no card da história, quer dizer `OWNER` ou `ADMIN`. O dono é um admin com um direito a mais: excluir o workspace.

## Permissões

O código não compara papéis, e sim permissões. A matriz abaixo existe num lugar só, `WorkspaceRole`, e a tela recebe as permissões já calculadas do servidor, então as duas não divergem.

| Permissão | O que cobre | `OWNER` | `ADMIN` | `MEMBER` | `VIEWER` |
|---|---|---|---|---|---|
| `VIEW` | Ler tudo: quadro, histórias, subtarefas, comentários, evidências, sprints, membros e repositórios; conectar ao canal de tempo real ([cowork.md](cowork.md)); sair do workspace | Sim | Sim | Sim | Sim |
| `COMMENT` | Comentar, e editar ou apagar os próprios comentários | Sim | Sim | Sim | Não |
| `EDIT_STORIES` | Criar, editar, mover e atribuir histórias; criar, editar e excluir subtarefas; enviar, ligar e remover as próprias evidências; planejar histórias em sprints; ligar história a repositório, criar branch e sincronizar PRs | Sim | Sim | Sim | Não |
| `DELETE_STORIES` | Excluir uma história | Sim | Sim | **Não** | Não |
| `MANAGE_WORKSPACE` | Nome, descrição e foto do workspace; configurações e colunas do quadro; criar, editar, iniciar, encerrar e excluir sprints; conectar, assumir e desconectar repositórios do GitHub; remover evidência de qualquer pessoa | Sim | Sim | Não | Não |
| `MANAGE_MEMBERS` | Convites; remover membros; trocar papéis; ler o histórico de mudanças de papel | Sim | Sim | Não | Não |
| `DELETE_WORKSPACE` | Excluir o workspace | Sim | Não | Não | Não |

> **Mudança para workspaces existentes: excluir histórias agora é só para admins.**
> Até aqui, qualquer membro podia excluir uma história. Excluir uma história é irreversível: leva junto as subtarefas, os comentários, o histórico e **os arquivos das evidências**, que somem do disco ou do bucket. Por isso, como no Jira, excluir uma história passa a exigir `DELETE_STORIES`, que só `OWNER` e `ADMIN` têm. Um `MEMBER` continua criando, editando e movendo histórias, e continua excluindo subtarefas.
>
> Fora isso, nada muda para quem já existe: todo `OWNER`, `ADMIN` e `MEMBER` continua com o mesmo papel e pode fazer o mesmo que antes. Ninguém ganha permissão nova; o único papel novo é `VIEWER`.

## 403 ou 404

- **Quem não é membro do workspace recebe 404** em qualquer rota dele, para não revelar que o workspace existe.
- **Um membro sem a permissão recebe 403**, com o `code` `PERMISSION_DENIED` e a permissão que faltou no campo `permission` da resposta.
- **A permissão é verificada antes de buscar o recurso.** Um leitor que tenta editar uma história que não existe recebe 403, e não 404: ele não pode editar histórias, existam ou não.
- **O papel vale na hora.** Ele é lido do banco a cada requisição; nenhum token ou sessão guarda o papel. Quem tem o papel trocado já é tratado pelo papel novo na requisição seguinte.

## Tokens de acesso pessoais

Um [token pessoal](tokens.md) nunca faz mais do que o seu papel permite. O que ele pode é a interseção do papel com o escopo:

| Papel no workspace | Token só leitura | Token leitura e escrita |
|---|---|---|
| `OWNER`, `ADMIN` | ver | tudo que o papel permite |
| `MEMBER` | ver | ver, comentar, editar histórias |
| `VIEWER` | ver | ver |

## Como trocar o papel de alguém

Um `OWNER` ou `ADMIN` troca o papel de qualquer membro para `ADMIN`, `MEMBER` ou `VIEWER` com `PUT /api/v1/workspaces/{id}/members/{userId}/role` e o corpo `{ "role": "VIEWER" }`. A resposta é o membro com o papel novo.

| Situação | Resposta |
|---|---|
| Quem pede não tem `MANAGE_MEMBERS` (um `MEMBER` ou `VIEWER`, inclusive tentando mudar o próprio papel) | 403 `PERMISSION_DENIED` |
| A pessoa não é membro do workspace | 404 |
| Mudar o papel do dono | 403 `OWNER_PROTECTED` |
| Tornar alguém `OWNER` | 422 |
| O workspace ficaria sem nenhum `OWNER` ou `ADMIN` | 409 `LAST_ADMIN` |
| O papel que a pessoa já tem | 200, nada muda |

Um admin pode rebaixar outro admin, e a si mesmo, como pode removê-los ([membros.md](membros.md)).

## Histórico de trocas de papel

Cada troca de papel fica registrada na tabela `workspace_activity`, separada do histórico das histórias (`story_activity`). A entrada guarda quem trocou (`actor_id`), de quem (`target_user_id`), o papel anterior e o novo, e quando.

- **Gravada junto com a troca.** O papel e a entrada são salvos na mesma transação: ou os dois ficam, ou nenhum.
- **Só o que mudou.** Escolher o papel que a pessoa já tem não cria entrada, e uma troca recusada (403, 404, 409, 422) também não.
- **Leitura só para admins.** `GET /api/v1/workspaces/{id}/activity` exige `MANAGE_MEMBERS`: `MEMBER` e `VIEWER` recebem 403 `PERMISSION_DENIED`, e quem não é do workspace recebe 404. O histórico não aparece em nenhuma outra resposta (lista de workspaces, workspace, membros).
- **Nomes na hora da leitura.** A resposta traz o nome e a foto atuais de quem trocou e o nome de quem teve o papel trocado. Se a conta foi excluída, o id e o nome vêm `null` e a tela mostra "Uma conta removida".
- **Até 100 entradas**, da mais nova para a mais antiga, como o histórico de uma história.
- **Some com o workspace.** Excluir o workspace apaga o histórico dele.

Por enquanto, só trocas de papel entram aqui. Entradas e saídas de membros ficaram de fora.

## Como os testes garantem a matriz

| Teste | O que garante |
|---|---|
| `WorkspaceRoleTest` | A matriz papel × permissão do domínio, linha por linha |
| `AuthorizationMatrixTest` | Cada caso de uso de workspace, chamado por cada papel com o `WorkspaceAccess` real e as portas mockadas: quem não tem a permissão recebe `PermissionDeniedException`, quem tem nunca recebe. Um caso de uso novo que dependa de `WorkspaceAccess` e não esteja na tabela faz o teste falhar |
| `WorkspaceRouteInventoryIT` | Toda rota em `/api/v1/workspaces/{id}` tem a permissão decidida em `WorkspaceRoutes`; uma rota nova sem decisão quebra o build |
| `AuthorizationIT` | Com PostgreSQL de verdade (Testcontainers) e a cadeia de segurança real: toda rota que exige mais que `VIEW` é chamada como `VIEWER` e como `MEMBER`, com um corpo válido, e responde 403 `PERMISSION_DENIED` exatamente onde o papel não alcança. Também cobre: membro edita mas não exclui história; a troca de papel vale na requisição seguinte; o histórico tem a entrada certa e nenhuma para o mesmo papel ou para trocas recusadas; só admins leem o histórico; o leitor ainda sai do workspace |
| `AdaptersTest` (FF-ADP-04) | Nenhum controller decide permissão |

## Na tela

A tela lê as permissões do campo `permissions` do workspace (`GET /api/v1/workspaces/{id}`) e consulta só ele, por um único helper `can(permissão)`. Ela não compara papéis. O que a pessoa não pode fazer some ou fica desabilitado com uma explicação:

- **Ao lado da sua foto**, no topo, aparece o seu papel no workspace aberto (Dono, Admin, Membro, Leitor).
- **Sem `EDIT_STORIES` (leitor):**
  - o botão **Criar** do topo, os botões **Criar história** do quadro e das colunas, o atalho `c` e o convite para criar a primeira história somem;
  - não dá para arrastar cards no quadro nem no planejamento, e um aviso diz que o papel é somente leitura;
  - a história e a subtarefa abrem em modo leitura: campos desabilitados, descrição mostrada já formatada, sem **Salvar** e sem os controles de subtarefas, critérios e evidências;
  - no backlog, os campos de cada linha ficam desabilitados e não há seleção em massa.
- **Sem `COMMENT`:** a caixa de novo comentário some, e também editar ou apagar os próprios comentários.
- **Sem `DELETE_STORIES` (membro e leitor):** **Excluir história** some do menu da história e da barra de ações em massa do backlog.
- **Sem `MANAGE_WORKSPACE`:** o card de edição do workspace some e o do quadro fica só para leitura; as ferramentas de coluna, de sprint e de repositórios somem.
- **Sem `MANAGE_MEMBERS`:** o card **Convites** some e os papéis aparecem como selos, sem seletor. A lista de membros continua visível para todos.

Se o papel mudar com a página aberta, a primeira ação recusada volta com 403 `PERMISSION_DENIED`. A tela mostra "Seu papel neste workspace não permite isso" e busca o workspace de novo, e a interface passa a refletir o papel novo.

## O que mais o dono garante

- O dono não sai nem é removido (veja [membros.md](membros.md)).
- O papel do dono não pode ser trocado, e ninguém pode virar `OWNER`.
- Sempre sobra pelo menos um `OWNER` ou `ADMIN`.

## Convites

Um convite pode dar o papel `ADMIN`, `MEMBER` ou `VIEWER`, nunca `OWNER`. Veja [convites.md](convites.md).
