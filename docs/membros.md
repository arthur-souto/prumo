# Membros: listar, remover e sair

Todo membro vê quem está no workspace. Donos e admins removem quem não faz mais parte do time, e qualquer pessoa pode sair por conta própria, com duas exceções: o dono e o último dono ou admin.

## Quem pode o quê

| Ação | `OWNER` | `ADMIN` | `MEMBER` | Fora do workspace |
|---|---|---|---|---|
| Ver a lista (nome, e-mail, papel, data de entrada) | Sim | Sim | Sim | 404 |
| Remover um `MEMBER` | Sim | Sim | 403 | 404 |
| Remover um `ADMIN` | Sim | Sim | 403 | 404 |
| Remover o `OWNER` | Não existe | 403 | 403 | 404 |
| Sair do workspace | 409 (ainda não há transferência de dono) | Sim | Sim | 404 |

- **E-mail visível para os membros:** o Prumo é uma ferramenta de time, auto-hospedada, e a lista mostra o e-mail de cada membro para todos os outros membros. Quem está fora do workspace recebe 404 e não vê nada.
- **O dono não sai nem é removido.** O workspace guarda quem é o dono (`workspaces.owner_id`), e ainda não existe transferência de dono. Se o dono não quer mais o workspace, ele pode excluí-lo.
- **Sempre sobra um dono ou admin.** Uma remoção ou saída que deixaria o workspace sem nenhum `OWNER` ou `ADMIN` é recusada (409, `LAST_ADMIN`). Hoje o dono fixo já garante isso; a regra fica no domínio para continuar valendo quando os papéis puderem ser trocados.
- **Remover a si mesmo é sair.** `DELETE /members/{seu-id}` segue exatamente as regras de `DELETE /members/me`.
- **O acesso acaba na hora.** A participação é lida do banco a cada requisição; não há cache nem token que guarde o papel. A próxima requisição de quem foi removido ao workspace recebe 404.
- **A pessoa continua existindo.** Remover alguém apaga só a participação (`workspace_members`), nunca o usuário. Ela continua com a conta e nos outros workspaces.

## API

| Endpoint | Descrição |
|---|---|
| `GET /api/v1/workspaces/{id}/members` | Os membros, com `id`, `name`, `avatarUrl`, `role`, `email` e `joinedAt`. Qualquer membro |
| `DELETE /api/v1/workspaces/{id}/members/{userId}` | Remove alguém. 204; 403 para `MEMBER`; 403 com `code: OWNER_PROTECTED` para o dono; 404 se a pessoa não é membro; 409 com `code: LAST_ADMIN` |
| `DELETE /api/v1/workspaces/{id}/members/me` | Sai do workspace. 204; 409 com `code: OWNER_CANNOT_LEAVE` para o dono ou `LAST_ADMIN` |

Os erros seguem o formato `application/problem+json` do resto da API, com `detail` em inglês e um `code` estável para as regras acima, que o front usa para mostrar a mensagem certa.
