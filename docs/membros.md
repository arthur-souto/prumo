# Membros: listar, remover e sair

Todo membro vê quem está no workspace. Donos e admins removem quem não faz mais parte do time, e qualquer pessoa pode sair por conta própria, com duas exceções: o dono e o último dono ou admin.

## Quem pode o quê

| Ação | `OWNER` | `ADMIN` | `MEMBER` | `VIEWER` | Fora do workspace |
|---|---|---|---|---|---|
| Ver a lista (nome, e-mail, papel, data de entrada) | Sim | Sim | Sim | Sim | 404 |
| Remover um `MEMBER` ou `VIEWER` | Sim | Sim | 403 | 403 | 404 |
| Remover um `ADMIN` | Sim | Sim | 403 | 403 | 404 |
| Remover o `OWNER` | Não existe | 403 | 403 | 403 | 404 |
| Trocar o papel de alguém | Sim | Sim | 403 | 403 | 404 |
| Sair do workspace | 409 (ainda não há transferência de dono) | Sim | Sim | Sim | 404 |

- **E-mail visível para os membros:** o Prumo é uma ferramenta de time, auto-hospedada, e a lista mostra o e-mail de cada membro para todos os outros membros. Quem está fora do workspace recebe 404 e não vê nada.
- **O dono não sai nem é removido.** O workspace guarda quem é o dono (`workspaces.owner_id`), e ainda não existe transferência de dono. Se o dono não quer mais o workspace, ele pode excluí-lo.
- **Sempre sobra um dono ou admin.** Uma remoção ou saída que deixaria o workspace sem nenhum `OWNER` ou `ADMIN` é recusada (409, `LAST_ADMIN`). Hoje o dono fixo já garante isso; a regra fica no domínio para continuar valendo quando os papéis puderem ser trocados.
- **Remover a si mesmo é sair.** `DELETE /members/{seu-id}` segue exatamente as regras de `DELETE /members/me`.
- **O acesso acaba na hora.** A participação é lida do banco a cada requisição; não há cache nem token que guarde o papel. A próxima requisição de quem foi removido ao workspace recebe 404.
- **A pessoa continua existindo.** Remover alguém apaga só a participação (`workspace_members`), nunca o usuário. Ela continua com a conta e nos outros workspaces.

## O que acontece com o trabalho de quem sai

Remover alguém e sair do workspace fazem a mesma coisa com os dados, numa única transação: ou tudo é gravado, ou nada.

| O quê | O que acontece |
|---|---|
| Participação (`workspace_members`) | Apagada. É a única linha removida |
| Histórias atribuídas à pessoa | Ficam sem responsável, todas de uma vez |
| Histórico das histórias | Ganha uma entrada `STORY_ASSIGNED` por história desatribuída, de "a pessoa" para "ninguém", feita por quem removeu (ou pela própria pessoa, se ela saiu) |
| Comentários | Ficam, com a pessoa como autora |
| Histórico anterior | Fica como estava; o que a pessoa fez continua no nome dela |
| Evidências | Ficam, com a pessoa como autora |
| Subtarefas | Nada muda: subtarefas não têm responsável no Prumo |
| A conta da pessoa | Continua existindo, nos outros workspaces também |

Se a remoção for recusada (403, 404 ou 409), nenhuma história é desatribuída.

## GitHub

Um repositório conectado usa o token de quem o conectou. Quando essa pessoa sai ou é removida, o Prumo **para de usar o token dela** para esse workspace: a sincronização seguinte não chama o GitHub e marca o repositório com o erro `CONNECTOR_LEFT` ("Quem conectou este repositório não está mais no workspace"). Para voltar a sincronizar, um dono ou admin abre **Repositórios** e clica em **Usar meu token** no repositório. Antes de trocar, o servidor confere com o GitHub que o token dessa pessoa enxerga o repositório; se não enxergar, nada muda e a tela mostra o motivo. O repositório continua o mesmo: os PRs ligados às histórias e às subtarefas, e as histórias ligadas a ele, ficam como estavam. Só muda de quem é o token usado.

Não desconecte para resolver isso: desconectar apaga os vínculos dos PRs e tira o repositório das histórias. Por isso a tela pede confirmação antes de desconectar e explica isso.

Se a **conta** de quem conectou for excluída, o repositório também continua no workspace, só que sem ninguém como dono do token (`connectedBy` nulo). Ele fica com `CONNECTOR_LEFT` até um dono ou admin usar o próprio token.

O mesmo botão aparece quando o token de quem conectou foi removido ou recusado pelo GitHub (`MISSING_TOKEN`, `INVALID_TOKEN`, `PERMISSION_DENIED`), e só para donos e admins que têm um token salvo.

**Aviso antes:** a confirmação de remover alguém, e a de sair, dizem quantos repositórios aquela pessoa conectou e que eles vão parar de sincronizar.

| Endpoint | Descrição |
|---|---|
| `PUT /api/v1/workspaces/{id}/repositories/{repoId}/connector` | Passa a sincronizar o repositório com o token de quem chama. `OWNER`/`ADMIN` (403 para `MEMBER`); 404 se o repositório não é do workspace ou o token não o enxerga (`NOT_FOUND`); 422 sem token (`MISSING_TOKEN`) ou com token recusado. A resposta traz `connectedBy` |

O Prumo não troca o token sozinho por outro membro: isso daria a alguém acesso ao GitHub com a credencial de outra pessoa sem ela saber.

## Na tela

Na aba **Membros** da barra lateral (`/workspaces/{id}/members`), aberta a todos os membros, o card **Membros** mostra uma tabela com foto, nome, e-mail, papel e data de entrada de cada pessoa (dono, admins e membros, nessa ordem; você aparece marcado com "(você)"). Enquanto carrega, aparecem linhas de esqueleto; se a lista não carregar, há um aviso com **Tentar de novo**.

- **Trocar papel:** quem tem `MANAGE_MEMBERS` (donos e admins) vê, na coluna **Papel**, um seletor com Admin, Membro e Leitor em cada linha, menos na do dono, que mostra só o selo (o papel do dono não muda). Escolher outro papel já salva. O resultado ("Zoe agora é Leitor") aparece num aviso e é anunciado para leitores de tela. Depois, a lista e as permissões da página são recarregadas, porque a troca pode ser a sua. Se o servidor recusar (por exemplo, o último admin), a mensagem da regra aparece e o seletor volta ao papel de antes. Membros e leitores veem o papel de cada pessoa como um selo, sem seletor.
- **Remover:** donos e admins veem o botão **Remover** em cada linha, menos na do dono e na própria. Antes de remover, uma confirmação diz o nome da pessoa e que as histórias dela ficam sem responsável. Depois, a lista é recarregada.
- **Sair do workspace:** no fim do card, para todos menos o dono (leitores inclusive), com confirmação. Ao sair, você vai para a lista de workspaces (`/`); se não sobrou nenhum, ela mostra o convite para criar um.
- **O dono** não vê o botão de sair, e sim a explicação de que ainda não dá para transferir o workspace (e que ele pode excluí-lo).
- **Erros do servidor** aparecem com a mensagem da regra (dono protegido, dono não sai, último dono ou admin, papel sem permissão), e não com um erro genérico. O resultado de uma remoção ou de uma troca de papel também é anunciado para leitores de tela.

Para donos e admins, o card termina com **Alterações recentes**: as últimas trocas de papel, com quem trocou, de quem, de qual papel para qual e quando ("Ana mudou o papel de Bob de Membro para Admin"). A lista é recarregada depois de cada troca feita ali. Membros e leitores não veem essa seção, e a tela nem pede o histórico para eles.

Logo abaixo, o card **O que cada papel pode fazer** explica os papéis e destaca o seu (veja [perfil.md](perfil.md#seu-papel-e-os-membros)).

## API

| Endpoint | Descrição |
|---|---|
| `GET /api/v1/workspaces/{id}/members` | Os membros, com `id`, `name`, `avatarUrl`, `role`, `email` e `joinedAt`. Qualquer membro |
| `DELETE /api/v1/workspaces/{id}/members/{userId}` | Remove alguém. 204; 403 para `MEMBER`; 403 com `code: OWNER_PROTECTED` para o dono; 404 se a pessoa não é membro; 409 com `code: LAST_ADMIN` |
| `PUT /api/v1/workspaces/{id}/members/{userId}/role` | Troca o papel (`{ "role": "VIEWER" }`). 200 com o membro; 403 sem `MANAGE_MEMBERS` ou com `code: OWNER_PROTECTED` para o dono; 404; 409 `LAST_ADMIN`; 422 para `OWNER`. Veja [permissoes.md](permissoes.md) |
| `GET /api/v1/workspaces/{id}/activity` | O histórico administrativo do workspace (trocas de papel), do mais novo para o mais antigo, até 100 entradas. Só `OWNER`/`ADMIN`; 403 `PERMISSION_DENIED` para `MEMBER` e `VIEWER`. Veja [permissoes.md](permissoes.md#histórico-de-trocas-de-papel) |
| `DELETE /api/v1/workspaces/{id}/members/me` | Sai do workspace. 204; 409 com `code: OWNER_CANNOT_LEAVE` para o dono ou `LAST_ADMIN` |

Os erros seguem o formato `application/problem+json` do resto da API, com `detail` em inglês e um `code` estável para as regras acima, que o front usa para mostrar a mensagem certa.
