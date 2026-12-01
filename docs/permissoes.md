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
| `VIEW` | Ler tudo: quadro, histórias, subtarefas, comentários, evidências, sprints, membros e repositórios; sair do workspace | Sim | Sim | Sim | Sim |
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

## O que mais o dono garante

- O dono não sai nem é removido (veja [membros.md](membros.md)).
- O papel do dono não pode ser trocado, e ninguém pode virar `OWNER`.
- Sempre sobra pelo menos um `OWNER` ou `ADMIN`.

## Convites

Um convite pode dar o papel `ADMIN`, `MEMBER` ou `VIEWER`, nunca `OWNER`. Veja [convites.md](convites.md).
