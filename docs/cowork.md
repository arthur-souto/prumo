# Cowork: tempo real no workspace

Cowork é o que o Prumo mostra ao vivo enquanto a equipe trabalha. A primeira peça é o **canal de tempo real** de cada workspace: uma conexão aberta do servidor para cada aba, por onde chegam as mensagens do workspace. Presença (quem está online e quem está vendo cada história) e o quadro ao vivo (as mudanças dos colegas aparecendo sem recarregar) usam esse mesmo canal.

## O canal

- **Um canal por workspace.** Cada aba aberta num workspace tem uma conexão com o canal dele. Uma mensagem publicada num workspace só chega a quem está nele.
- **Só membros.** Conectar exige a permissão `VIEW` (qualquer papel). Quem não é membro recebe **404**, como em qualquer rota do workspace, e nenhuma conexão é aberta. A participação é conferida no banco a cada conexão, sem cache.
- **Saiu, desconectou.** Quem sai do workspace ou é removido tem as conexões dele naquele workspace fechadas na hora, não quando o token vencer.
- **Snapshot a cada conexão.** A primeira mensagem de toda conexão (e de toda reconexão) é um `presence.snapshot` com o estado atual da presença, que dispensa reenviar o que mudou nela. Logo depois vem um `workspace.sync`, e, para o quadro ao vivo, os eventos que a aba perdeu (veja [Reconexão](#reconexão-reenvio-ou-recarga)).
- **A conexão fecha quando o token vence.** O servidor lê a validade do token uma vez, ao conectar, e fecha a conexão nessa hora. A aba reconecta pelo front, que renova a sessão antes (`src/proxy.ts`). Assim, uma conexão nunca dura mais que o token que a abriu.
- **Sem banco.** Nada do canal é gravado: tudo fica em memória e some quando o backend reinicia (as abas reconectam sozinhas).

## Presença

Quem está no workspace vê quem mais está online nele e qual história cada pessoa está vendo.

**Na tela:**

- **Na barra do topo**, em todas as telas do workspace (quadro, backlog, sprints, membros...), aparecem as fotos de quem mais está online, até 5. Passar o mouse ou focar uma foto mostra o nome. Acima de 5, um "+N" lista os outros nomes. Para leitores de tela, o grupo se anuncia como "3 pessoas online: Ana, Bruno e Carla". Se ninguém mais está online, nada aparece. Em telas de celular (até 36rem) as fotos ficam escondidas, por falta de espaço.
- **No card da história**, um olho com as fotos de quem está com ela aberta ("Ana está vendo esta história", no texto alternativo e ao passar o mouse).
- **Na história aberta**, uma linha "Ana também está vendo esta história" (ou "Ana e Bruno também estão...").
- As fotos usam a mesma cor de fundo da pessoa em todo o app, e as animações de entrada somem com "reduzir movimento" ligado no sistema.

- **Quem está editando.** Quando alguém digita no título ou na descrição de uma história aberta, as outras pessoas veem "Ana está editando a descrição" acima do campo (`EditingNotice`). É um aviso, não um bloqueio: as duas podem digitar, e o salvar passa pela mesclagem (veja "Edição simultânea").
  - **Como funciona.** O heartbeat ganha um `editing` opcional (`title` ou `description`), que só vale com uma história aberta (`storyKey`) e só para quem tem `EDIT_STORIES`; para quem só lê, o servidor o ignora sem erro. A mudança sai como `presence.editing {userId, editing: [{storyKey, field}]}` para todos menos a própria pessoa, e `presence.snapshot`/`presence.joined` trazem `editing` em cada pessoa (campo aditivo). Uma pessoa com várias abas mostra a soma dos campos.
  - **Regra dos 60 s.** O front só manda o campo enquanto a pessoa está com ele em foco e digitou nos últimos 60 s (`EDITING_IDLE_MS`); depois disso o próximo aviso sai sem `editing` e o aviso some para os outros. Sair do campo, fechar a história ou fechar a gaveta o encerra na hora. Uma aba que some leva o `editing` junto, pela regra normal de heartbeat (30 s).
  - **Cobertura.** Título e descrição. Os outros campos (prioridade, pontos, rótulos, critérios) não têm indicador: a mesclagem cobre o resto.
- **Quem aparece:** as outras pessoas com o workspace aberto em alguma aba. Ninguém vê a si mesmo. Quem está em várias abas aparece uma vez só, e "vendo" é a soma das histórias abertas nas abas dela.
- **Quem vê:** só os membros do workspace, de qualquer papel. O que é compartilhado: id, nome, foto e a chave da história aberta. Nunca o e-mail, nunca o papel.
- **Heartbeat.** Cada aba avisa o servidor a cada 10 s que continua aberta, e na hora em que abre ou fecha uma história. A participação no workspace é conferida a cada aviso (`VIEW`), sem cache: quem perdeu o acesso para de aparecer.
- **Quando some.**
  - A aba que fica 30 s sem avisar sai.
  - A aba cuja conexão fechou sai depois de uns 5 s, a menos que reconecte ou volte a avisar antes. Assim uma reconexão não faz o avatar piscar.
  - A pessoa some com a última aba dela.
  - Quem sai ou é removido do workspace some na hora, e os outros são avisados.
- **A pessoa é quem está autenticado.** O servidor nunca aceita um id de usuário vindo do cliente. O `sessionId` só identifica a aba, e a chave da história é validada.
- **Limites.**
  - Cada aba pode mandar até 10 avisos por intervalo de heartbeat, e cada pessoa até 30 (somando abas e workspaces). O que passar disso é ignorado.
  - Cada pessoa tem até 10 abas contadas por workspace (sai a mais antiga).
  - Cada workspace mostra até 500 pessoas.
- **Logs** só em nível `debug`.

## Quadro ao vivo

O que um membro muda no quadro chega aos outros membros com o workspace aberto, sem recarregar: o servidor publica um **evento** no canal a cada mudança.

**O que é ao vivo:**

- histórias: criar, editar (título, descrição, prioridade, pontos, etiquetas, critérios e o checklist deles), mover, excluir, atribuir, planejar numa sprint, ligar a um repositório;
- subtarefas: criar, editar, mudar o status (pela tela ou pela automação do GitHub), excluir, criar a branch;
- comentários: novo, editado, excluído;
- pull requests sincronizados do GitHub (na história e na subtarefa) e as mudanças que a automação faz por causa deles;
- histórias que ficam sem responsável quando alguém sai do workspace;
- o que muda o quadro inteiro (criar, renomear, reordenar ou excluir colunas, configurações do quadro, iniciar, encerrar ou excluir sprint) vira um aviso único para recarregar o quadro.

**Na tela:**

- O card que um colega moveu vai para o lugar certo (logo abaixo da história que ficou acima dele), com um contorno rápido. Um card novo aparece com um fade, no fim da coluna. Uma história editada é buscada uma vez e atualizada no lugar. As animações somem com "reduzir movimento" ligado.
- O progresso das subtarefas no card muda na hora; com a história aberta, a lista de subtarefas é lida de novo.
- Comentários novos, editados e excluídos aparecem na história (ou na subtarefa) aberta. O que você está digitando não é tocado: o rascunho de um comentário novo e o texto do comentário que você está editando ficam como estão. Se o comentário que você edita for excluído em outro lugar, o editor fecha com um aviso curto.
- Se a história que você está vendo for excluída por outra pessoa, ela fecha com um aviso que diz quem excluiu ("Ana excluiu esta história."). Mudanças comuns não geram aviso.
- **Arrastando um card**, os eventos que chegam esperam e são aplicados quando você solta. Nenhum card se mexe debaixo do ponteiro.
- **Mudanças de coluna, de configuração, de sprint e em massa** recarregam o quadro inteiro.

**O que não é ao vivo:** evidências, sprints fora iniciar, encerrar e excluir (criar, editar), membros e convites, perfil. Quem estiver olhando vê essas mudanças ao recarregar, como antes.

### Eventos

Cada evento é uma mensagem do canal com um cabeçalho comum ao lado de `type` e `payload`:

```json
{
  "type": "story.moved",
  "epoch": "6f1c…",
  "version": 42,
  "at": "2026-12-01T12:00:00Z",
  "origin": "0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21",
  "actor": { "userId": "…", "source": "USER" },
  "payload": { "storyId": "…", "key": "PRU-7", "fromColumnId": "…", "columnId": "…", "afterStoryId": "…", "columnSource": "USER" }
}
```

| `type` | `payload` | O que o cliente faz |
|---|---|---|
| `story.created`, `story.updated` | `{ storyId, key, changed: [...] }` (`changed` vazio na criação; campos: `title`, `description`, `priority`, `points`, `labels`, `criteria`, `assignee`, `sprint`, `repository`, `pullRequests`) | busca `GET .../stories/{key}` e atualiza o card |
| `story.moved` | `{ storyId, key, fromColumnId, columnId, afterStoryId, columnSource }`; `afterStoryId` é a história logo acima no banco quando o evento ganha a versão (`null` = topo; veja [Ordem](#ordem)) | move o card, sem buscar nada |
| `story.deleted` | `{ storyId, key }` | tira o card |
| `subtask.created`, `subtask.updated`, `subtask.deleted` | `{ subtaskId, key, storyId, storyKey, changed, progress: { total, done } }`; `progress` é o da história depois da mudança | atualiza o progresso no card e a lista aberta |
| `comment.created`, `comment.updated` | `{ commentId, storyKey, subtaskKey, comment }`, com `comment` no formato da lista de comentários, sem `mine` | mostra o comentário |
| `comment.deleted` | `{ commentId, storyKey, subtaskKey }` | tira o comentário |
| `board.changed` | `{ reason }`: `columns`, `settings`, `sprint`, `bulk` ou `too-large` | recarrega o quadro |

- **`actor`** é quem fez: um membro (`source: "USER"`) ou a sincronização do GitHub (`source: "GITHUB"`, `userId` nulo).
- **Só o que qualquer membro já lê.** Ids, chaves, nomes e fotos de autores, texto de comentários. Nunca e-mail, papel ou token. Todo evento vai para todos os membros conectados (`VIEW`), e só para os do próprio workspace.
- **Mudanças em massa.** Uma operação que mexe em mais de 20 histórias (por exemplo, uma sincronização do GitHub com muitos pull requests) manda um único `board.changed` com `reason: "bulk"` em vez de um evento por card. Uma operação nunca gera mais de 20 eventos de card.
- **Tamanho.** Um evento maior que `PRUMO_REALTIME_EVENTS_MAX_EVENT_CHARS` vai resumido (um comentário longo vai sem o texto, e o cliente busca a lista) ou, sem forma resumida, como `board.changed` com `reason: "too-large"`.

### Versões e época

- Cada workspace tem uma **versão** que só cresce: cada evento recebe a seguinte. `GET /api/v1/workspaces/{id}/board` devolve `sync: { epoch, version }`, lida **antes** das histórias: o que veio depois dessa versão pode ou não estar nas histórias, e aplicar um evento duas vezes não estraga nada.
- A **época** (`epoch`) nomeia o log de eventos. O log fica em memória e nasce com o backend, com uma época aleatória: depois de um reinício a época muda, e versões de épocas diferentes não se comparam. Para o cliente, época diferente quer dizer recarregar o quadro.

### Ordem

Cada workspace tem um **sequenciador**: um lock em volta de "dar a próxima versão, guardar o evento e enfileirar nas conexões do workspace". Duas requisições publicando ao mesmo tempo não se intercalam, e toda conexão recebe os eventos na ordem das versões. Os eventos de uma mesma operação saem juntos, com versões seguidas.

Escrever na conexão não acontece com o lock nem na thread da requisição: cada conexão tem sua fila, escrita por uma thread virtual, uma por vez. Um cliente lento só atrasa a si mesmo. Se a fila dele passar de `PRUMO_REALTIME_EVENTS_MAX_QUEUED_PER_STREAM` mensagens, a conexão é fechada e a aba reconecta.

**A posição de um move é lida sob o lock.** Duas requisições podem salvar dois moves para a mesma coluna numa ordem e publicá-los na outra (salvar e publicar são passos separados). Se o evento carregasse a vizinha que o move achou na hora, as abas aplicariam uma ordem diferente da do banco, e no banco duas histórias movidas ao mesmo tempo para uma coluna vazia até ficam com o mesmo rank. Por isso o evento do move leva um `LatePayload`: o log o monta já com o lock do workspace, lendo a coluna naquele momento (uma consulta por move) para achar a história logo acima. Se a coluna não puder ser lida, ou a história já não estiver nela, vale o que o move achou. Aplicados na ordem das versões, os eventos terminam com a ordem do banco (`RealtimeIT`, dois clientes movendo ao mesmo tempo).

Os casos de uso publicam pelo `WorkspaceEvents` como **última instrução**, depois da última escrita (em `DeleteStoryService`, depois de apagar). Os serviços não são transacionais (só os adaptadores de persistência são): publicar antes poderia anunciar uma mudança que não foi salva. Um caminho que lança exceção não publica nada.

### Reconexão: reenvio ou recarga

Toda conexão (e reconexão) leva a posição do quadro da aba: `GET .../realtime?sessionId=…&epoch=…&since=…`. O servidor responde, nesta ordem e antes de qualquer evento novo do workspace (tudo dentro do sequenciador):

1. `presence.snapshot`;
2. `workspace.sync` com `{ epoch, version, resync, replayed }`: a posição atual do workspace, se a aba precisa recarregar e quantos eventos vêm a seguir;
3. os eventos que a aba perdeu, de `since + 1` até `version`, idênticos aos originais.

`resync: true` (e nenhum evento reenviado) quando a aba não consegue alcançar o servidor pelo log:

- a época é outra (o backend reiniciou);
- `since` é maior que a versão atual;
- faltam mais de `PRUMO_REALTIME_EVENTS_MAX_REPLAY` eventos;
- o buffer já não tem todos os que faltam (passou do tamanho, do total de caracteres ou da retenção).

Nesses casos a aba recarrega o quadro inteiro, como num buraco. Sem `epoch` e `since` (uma tela que não é o quadro), vem só o `workspace.sync`, sem reenvio. Os dois vão juntos ou nenhum: `epoch` precisa ser um UUID e `since` um número de até 15 dígitos, senão a resposta é 400 com uma mensagem fixa, sem repetir o valor. O route handler do Next valida o mesmo e, se algo estiver malformado, conecta sem posição (a aba então recarrega no primeiro evento fora de ordem).

O reenvio não muda nada para quem já está conectado: cada aba só recebe o que perdeu, na sua própria fila. Quanto cada aba pode pedir é limitado por `MAX_REPLAY` e pelo buffer; o servidor nunca guarda mais que o configurado.

### Eco: a aba que fez a mudança

A aba que fez a mudança já a mostra. Para não aplicá-la de novo, cada mudança vai com o id da aba (o mesmo `sessionId` do canal) no cabeçalho `X-Prumo-Session`, e os eventos que ela causa voltam com esse id em `origin`. A aba ignora os eventos com o seu `origin`; as outras abas da mesma pessoa os aplicam.

- O `sendJson` e o `uploadFile` do front mandam o cabeçalho enquanto há um canal aberto; o proxy do Next repassa ao backend só esse cabeçalho, e só se for um UUID.
- No backend, um filtro (`RequestOrigin.Filter`) guarda o valor na requisição se for um UUID; qualquer outra coisa é ignorada.
- É só uma dica para o navegador: nunca identifica ninguém nem autoriza nada. Mudanças da sincronização do GitHub (agendada ou pedida por alguém) vão com `origin` nulo, para todas as abas.
- **Exceção:** um `story.moved` com o `origin` da aba, mas que ela não fez com as próprias mãos, é aplicado. Por exemplo, a história que o servidor leva para Done quando a última subtarefa é concluída por essa aba. Aplicar um evento já visível não muda nada na tela.

### No cliente

O hook `useLiveBoard` (no quadro) e as funções puras de `src/lib/board-events.ts` aplicam os eventos:

- **Posição.** A aba guarda a época e a última versão aplicada, a partir do `sync` do quadro. A versão seguinte é aplicada; uma versão já vista é descartada; um buraco, ou outra época, recarrega o quadro, que traz a nova posição. Eventos que chegam durante a recarga esperam e depois passam pela mesma regra.
- **Reconexão.** A cada (re)conexão o `RealtimeProvider` pergunta ao quadro onde ele está (`useResumeFrom`) e manda essa posição. Os eventos reenviados passam pela mesma regra de ordem. Com `resync`, ou se o quadro está sem posição (a última recarga falhou), a aba recarrega o quadro. Durante uma recarga, a conexão abre sem posição; a recarga traz a nova.
- **Idempotente.** Os cards são atualizados por id, e o layout nunca repete um card. Uma história buscada só substitui a do quadro se ela não for mais antiga: pela `version` da própria história quando as duas têm uma, senão pelo `updatedAt`.
- **Aba escondida.** Continua aplicando os eventos. Se ficar escondida por `HIDDEN_RELOAD_AFTER_MS` (60 s, em `useLiveBoard.ts`) ou mais, lê o quadro inteiro uma vez ao voltar a ser exibida, porque o navegador pode ter atrasado ou congelado a conexão. Ausências menores não recarregam.
- **Sem canal, nada muda.** Se o canal não abrir, o quadro funciona como antes, sem dados ao vivo.

## Edição simultânea

Duas pessoas podem abrir a mesma história e salvar. Sem proteção, quem salva por último apaga a edição da outra sem aviso. Esta seção descreve o que o servidor faz para impedir isso (PRU-60: versão e 409 na PRU-61, mesclagem por campo na PRU-62).

**O que protege:** a edição de uma história (`PUT /stories/{key}`). Quem salva a partir de uma cópia desatualizada recebe 409 e **nada é gravado**.

**O que não protege:** mover, atribuir, planejar, o checklist e a vinculação de repositório mudam a história, mas não pedem a versão. Eles nunca são recusados por causa da versão que a tela tinha, mas cada um deles **muda a versão** (veja abaixo). Também não há mesclagem dentro de um texto: a descrição é comparada inteira.

### A versão da história

- Cada história tem o seu próprio contador `version` (coluna `user_stories.version`, migration V26), que começa em 0. **Não** é a versão do quadro ao vivo, que conta eventos do workspace e zera a cada época.
- Ele cresce em **toda gravação da linha da história**: uma edição, um movimento, uma atribuição, a vinculação de um repositório, o encerramento de um sprint que tira a história dele, a remoção de um membro que deixa a história sem responsável. Uma gravação que não muda nada também conta.
- Consequência: uma pessoa que editou o título e, nesse meio tempo, alguém moveu o card tem a versão desatualizada, mesmo sem ter mexido no mesmo campo. Com `base` (abaixo), a edição é mesclada sozinha; sem ele, recebe 409.
- No servidor, o controle é o `@Version` do JPA em `UserStoryEntity`. O `UpdateStoryService` compara a versão enviada antes de gravar (resposta rápida) e o banco confirma na gravação (quem perde a corrida recebe `StoryChangedException`, que o adaptador de persistência traduz do erro do JPA). Uma versão antiga falha antes de qualquer linha de rótulos ou checklist ser tocada.
- `StoryResponse` e o evento `story.updated` (e `story.moved`) trazem `version`. O quadro usa esse número, e não o `updatedAt`, para saber qual cópia é mais nova.

### Quem pode receber 409 por causa da versão

| Quem grava | O que acontece quando perde a corrida |
|---|---|
| Edição da história (`UpdateStoryService`) | Relê e compara de novo, até 3 vezes; se ainda estiver desatualizada, responde 409 `STORY_VERSION_CONFLICT`. |
| Mover pelo quadro, atribuir, planejar, checklist, vincular repositório, encerrar sprint, excluir coluna | Respondem 409 `STORY_CHANGED` e a tela tenta de novo. Não repetem sozinhos. |
| Automação (subtarefa concluída, pull request, `SubtaskWorkflow.moveStory`) | Relê a história e move de novo, até 3 vezes. |
| Sincronização agendada com o GitHub | Trata cada história separadamente; o que falhar é refeito no próximo ciclo. |

### A resposta 409

`application/problem+json` com o código `STORY_VERSION_CONFLICT`:

```json
{
  "status": 409,
  "code": "STORY_VERSION_CONFLICT",
  "currentVersion": 4,
  "current": { "key": "PRU-1", "title": "…", "version": 4 },
  "conflicts": []
}
```

`current` é a história como está agora, no mesmo formato da resposta de `GET`. `conflicts` lista os campos em que as duas pessoas mudaram diferente (veja a mesclagem abaixo) e fica vazio quando a edição não trouxe `base`, ou quando a história continuou mudando enquanto a mesclagem era gravada.

### Mesclagem por campo

O `PUT` aceita, além de `version`, um `base` opcional: os valores dos campos (título, descrição, prioridade, pontos, rótulos, critérios) como o formulário os tinha quando foi carregado. Com ele, uma edição de versão antiga é mesclada **no servidor**, campo a campo, em três vias: `base` (de onde a pessoa partiu), `theirs` (o que está gravado agora) e `mine` (o que ela envia).

| Situação do campo | Resultado |
|---|---|
| `mine` = `base` (a pessoa não mexeu) | fica o `theirs` |
| `theirs` = `base` (ninguém mais mexeu) | vale o `mine` |
| `mine` = `theirs` (a mesma mudança) | vale o `mine`, sem conflito |
| qualquer outra coisa | **conflito** |

Qualquer conflito responde 409 e **nada é gravado**; nenhum campo é aplicado pela metade. Exemplo: a Ana muda o título e a Bia, partindo da mesma versão, muda a prioridade e a descrição. Ao salvar depois, a Bia tem os três campos: o título da Ana, a prioridade e a descrição dela. Se as duas mudaram o título, a Bia recebe `conflicts: [{"field":"title","base":"Original","current":"Título da Ana","mine":"Título da Bia"}]`.

- **Campos inteiros.** Rótulos e critérios são comparados como um campo só (a lista inteira, com a ordem e os itens marcados), e a descrição como um texto só. Duas pessoas editando linhas diferentes da mesma descrição entram em conflito: não há mesclagem dentro do texto.
- **Normalização.** `base` e `mine` passam pela mesma limpeza da edição comum (título sem espaços nas pontas, texto em branco vira nulo, rótulos únicos sem diferenciar maiúsculas, itens em branco descartados) antes de comparar, então espaço a mais não vira conflito. Um item de critério mantém o id se o `base` ou a história gravada o conhecem.
- **O que fica no histórico e no evento.** Só os campos que a edição realmente mudou. Uma mesclagem que não acrescenta nada (a pessoa não mexeu em nada que as outras não tenham coberto) não grava, não registra e não publica evento, e devolve a história como está.
- **Corrida na gravação.** Se alguém grava entre a leitura e a escrita, a mesclagem é refeita sobre a história relida, até 3 vezes.
- Sem `base`, uma edição de versão antiga continua sendo só recusada (409 com `conflicts` vazio).

### No front

O formulário da história (`StoryDrawer`) guarda, além do que a pessoa digita, a **base** (os valores dos campos como estavam na última vez em que ele estava em dia com a história) e a **versão** dessa base. As regras são funções puras em `src/lib/story-edit.ts`:

- **Mudança de outra pessoa enquanto o formulário está aberto** (evento ao vivo): um campo que só ela mudou é **substituído** pelo valor dela, e um aviso lista quais campos foram; o que a pessoa digitou em outros campos fica. Se as duas fizeram a mesma mudança, só a base avança. Se as duas mudaram o mesmo campo de formas diferentes, o texto da pessoa fica e a **versão não avança**, para o salvar passar pela mesclagem do servidor em vez de sobrescrever.
- **Ao salvar**, vão `version`, os campos e a `base`. O servidor mescla o que puder.
- **409 com `conflicts`**: abre o `ConflictDialog`. Para cada campo em conflito mostra o valor da pessoa e o da outra, e, na descrição, as linhas que diferem (`src/lib/text-diff.ts`, diferença por linha). A pessoa escolhe **o meu**, **o da outra pessoa** ou, em título e descrição, **combinar à mão** (um campo de texto que começa pelo texto dela); há atalhos "manter tudo o meu" e "aceitar tudo o dela", e "copiar o meu texto". "Aplicar e salvar" só habilita depois de escolher todos; ele parte da história como está agora e salva de novo. "Voltar ao formulário" fecha sem perder nada.
- **409 sem `conflicts`** (a história continuou mudando durante a gravação): o texto digitado fica e há o botão "Carregar a última versão".
- **Nenhum texto digitado se perde sozinho**: só some quando a pessoa escolhe o valor da outra, carrega a última versão ou fecha a gaveta descartando.
- **Acessibilidade.** O diálogo é um `dialog` do Radix (foco preso e devolvido, Esc fecha); cada campo é um `fieldset` com `legend` e opções `radio`; o aviso de mudança de outra pessoa é `role="status"`; as diferenças não dependem só de cor (prefixos `+`/`-`).

## Arquitetura

```mermaid
sequenceDiagram
    participant B as Navegador (RealtimeProvider)
    participant N as Next (route handler /api/workspaces/{id}/realtime)
    participant C as RealtimeController
    participant U as OpenRealtimeChannelService
    participant L as InMemoryWorkspaceEventLog
    participant R as SseEmitterRegistry

    B->>N: GET ?sessionId=…&epoch=…&since=… (cookie httpOnly)
    N->>C: GET /api/v1/workspaces/{id}/realtime (Bearer)
    C->>U: execute(usuário, workspace, sessão, validade do token, posição)
    U->>U: WorkspaceAccess.require(VIEW) (404 para quem não é membro)
    U->>L: join(workspace, posição, abrir) (WorkspaceEventPort)
    Note over L: sob o sequenciador do workspace
    L->>R: open(...) e send(snapshot), pelo caso de uso
    L->>R: send(workspace.sync) e os eventos perdidos
    C->>R: emitter(stream)
    R-->>N: text/event-stream
    N-->>B: repassa byte a byte
    Note over R: casos de uso publicam por RealtimePublisherPort<br/>(broadcast, broadcast exceto alguém, para uma pessoa, fechar)
```

A presença em si fica no domínio (`WorkspacePresence`, sem framework), guardada pela porta `PresenceRegistryPort` (adaptador `InMemoryPresenceRegistry`, um lock por workspace). Os casos de uso `SendPresenceHeartbeat`, `DisconnectPresenceSession` (chamado pelo registro quando a última conexão de uma aba fecha) e `ExpirePresence` (rodado pelo `PresenceSweeper` a cada `PRUMO_REALTIME_SWEEP_INTERVAL`) compartilham o `Presences`, que muda o registro e avisa os outros. Sair ou ser removido do workspace passa pelo mesmo `Presences`.

**Por que SSE e não WebSocket.** As mensagens vão quase todas do servidor para o navegador. SSE é HTTP comum: passa pelo route handler do Next com o cookie httpOnly (o token nunca vai para o navegador nem para uma URL) e funciona com proxies que já atendem o app. Um route handler do Next não mantém um WebSocket. O que vai do navegador para o servidor (como o heartbeat de presença) é um `POST` comum.

**Quadro ao vivo.** Os casos de uso juntam o que mudaram num `WorkspaceEvents.Batch` (classe comum em `application/usecase`, sem anotações do Spring, montada no `UseCaseConfig`) e o publicam pela porta `WorkspaceEventPort`. O adaptador `InMemoryWorkspaceEventLog` fica ao lado do `SseEmitterRegistry`, em `adapter/in/web/realtime`: publicar é enfileirar nas conexões dele sob o lock do workspace, e o `origin` vem da requisição. Abrir uma conexão também passa por ela (`join`): o caso de uso entrega à porta o que abrir e o snapshot, e o adaptador faz isso sob o lock, seguido do `workspace.sync` e do reenvio. Assim nenhum evento novo pode cair entre o snapshot e o reenvio, nem chegar antes dele. O teste `LiveBoardPublishersTest` falha se uma classe da aplicação escrever por `StoryRepositoryPort`, `SubtaskRepositoryPort` ou `CommentRepositoryPort` sem publicar (ou sem estar na lista de exceções, com o motivo).

**Por que o registro de conexões fica em `adapter/in/web/realtime`.** O `SseEmitterRegistry` guarda os `SseEmitter`, que são as respostas das requisições que o adaptador web recebeu. Ele implementa as portas de saída `RealtimeChannelPort` e `RealtimePublisherPort`, e o controller pega com ele o emitter da conexão que o caso de uso abriu. Se ficasse em `adapter/out`, o controller dependeria de um adaptador de saída, o que a FF-ADP-01 proíbe; e o controller também não pode falar com a implementação de um caso de uso (FF-ADP-03). A autorização continua no caso de uso (`WorkspaceAccess`), e o controller não conhece permissões (FF-ADP-04).

**Por que um route handler próprio.** O proxy genérico `/api/workspaces/{id}/[...path]` lê a resposta inteira como JSON antes de repassar. O canal tem um route handler só dele, que roda em Node, nunca é cacheado (`dynamic = "force-dynamic"`) e repassa o corpo do backend enquanto ele chega. Fechar a aba cancela a requisição, e o cancelamento fecha a conexão com o backend.

## Mensagens

Cada evento SSE traz um JSON `{ "type": "...", "payload": {...} }` no campo `data`. Linhas de comentário (`:keep-alive`) só mantêm a conexão viva.

| `type` | Quando | `payload` |
|---|---|---|
| `presence.snapshot` | Primeira mensagem de toda conexão | `{ "members": [{ "userId", "name", "avatarUrl", "viewing": ["PRU-1"], "editing": [{ "storyKey", "field" }] }] }`: todos online, menos quem recebe |
| `presence.joined` | Alguém ficou online no workspace | `{ "userId", "name", "avatarUrl", "viewing": [...], "editing": [...] }` |
| `presence.left` | A última aba de alguém sumiu, ou a pessoa saiu do workspace | `{ "userId" }` |
| `presence.viewing` | As histórias abertas por alguém mudaram | `{ "userId", "viewing": [...] }` |
| `presence.editing` | Os campos em que alguém digita mudaram (`title` ou `description`) | `{ "userId", "editing": [{ "storyKey": "PRU-1", "field": "description" }] }` |
| `workspace.sync` | Logo depois do snapshot, em toda conexão | `{ "epoch", "version", "resync", "replayed" }`: veja [Reconexão](#reconexão-reenvio-ou-recarga) |

Os eventos do quadro ao vivo (`story.*`, `subtask.*`, `comment.*`, `board.changed`) estão em [Quadro ao vivo](#quadro-ao-vivo).

As mensagens sobre uma pessoa vão para todos do workspace menos ela.

Nas mensagens só vai o que todo membro já vê: id, nome e foto da pessoa e a chave da história aberta. Nunca e-mail, nunca papel.

## Rotas

| Rota | O quê |
|---|---|
| `GET /api/v1/workspaces/{id}/realtime?sessionId={uuid}[&epoch={uuid}&since={versão}]` | Abre a conexão (`text/event-stream`). `VIEW`; 404 para quem não é membro; 401 sem token. `sessionId` identifica a aba: uma nova conexão da mesma aba substitui a anterior. `epoch` e `since`, juntos, pedem o reenvio do que a aba perdeu; 400 se malformados |
| `POST /api/v1/workspaces/{id}/presence/heartbeat` | Corpo `{ "sessionId": "<uuid>", "storyKey": "PRU-1" \| null }`, responde 204. `VIEW`; 404 para quem não é membro; 400 se `sessionId` não for UUID ou `storyKey` não tiver o formato de uma chave (`ABC-123`) |

No front, a aba conecta por `GET /api/workspaces/{id}/realtime?sessionId={uuid}`, que repassa a conexão com o token do cookie, e manda o heartbeat por `POST /api/workspaces/{id}/presence/heartbeat`, pelo proxy comum.

## No front

O `RealtimeProvider` (em `src/lib/realtime`) abre a conexão de cada aba enquanto ela está num workspace.

- **Reconexão sozinha**, com espera exponencial e aleatória (de 1 s até 30 s), para as abas não voltarem todas no mesmo instante. Uma conexão que durou pelo menos 10 s zera a espera.
- **401:** tenta de novo uma vez, na hora; a requisição passa pelo `src/proxy.ts`, que renova a sessão. Se vier 401 de novo, para.
- **403 ou 404:** para de vez.
- **Sem canal, tudo funciona.** Se a conexão nunca abrir, o quadro e o resto funcionam como antes, sem erro na tela; só não há dados ao vivo. O estado da conexão aparece no indicador ao lado de quem está online (abaixo).
- **API:** `useRealtime(type, handler)` recebe as mensagens de um tipo (o payload e a mensagem inteira, com o cabeçalho dos eventos do quadro); `useRealtimeTypes(types, handler)` faz o mesmo para vários tipos na ordem em que chegam; `useRealtimeStatus()` dá o estado (`connecting`, `open`, `reconnecting`, `closed`); `useRealtimeSession()` dá o id da aba.
- **Presença:**
  - O `PresenceProvider` monta a lista de quem está online a partir do snapshot e das mensagens `presence.*`, e manda o heartbeat da aba:
    - a cada 10 s;
    - na hora em que a história aberta muda (o parâmetro `?story=` da URL);
    - quando o canal (re)abre;
    - quando a aba volta a ficar visível.
  - Se o canal fechar de vez, ou ficar mais de 30 s tentando reconectar, a lista é esvaziada, para não mostrar presença velha.
  - `usePresence()` dá `others` (todos os outros online) e `viewersOf(chave)` (quem está com uma história aberta).
- **Indicador da conexão** (`ConnectionStatus`, na barra do topo, antes dos avatares de presença):
  - `open` → **Ao vivo** (só um ponto verde; o texto fica para leitores de tela e no `title`);
  - `connecting` e `reconnecting` → **Reconectando…** (ponto amarelo pulsando, sem animação com "reduzir movimento");
  - `closed` e `idle` → **Offline** (ponto cinza).
  - Uma mudança só aparece se durar `SHOW_AFTER_MS` (2 s): uma queda rápida não pisca nem é anunciada. A primeira conexão também não é anunciada.
  - As mudanças são anunciadas numa região `role="status"` (educada), em pt e en.
  - Em telas pequenas (até 36rem) ele some junto com os avatares, como a presença.
- **Quadro desatualizado.** Se um canal que já abriu ficar fora por `STALE_BOARD_AFTER_MS` (5 s, em `useLiveBoard.ts`), o quadro mostra um aviso ("este quadro pode estar desatualizado"). Ele some quando a reconexão termina de alcançar o servidor: com o `workspace.sync`, ou, se ele pedir `resync`, quando a recarga der certo. Um canal que nunca abriu não gera aviso: o quadro funciona sem ele, como antes.
- **Aba em segundo plano.** Uma aba escondida (outra aba à frente, janela minimizada) continua presente por 2 minutos. Depois disso conta como ausente: para de mandar heartbeat e some para os outros em até 30 s. Volta na hora em que a aba fica visível. Um prazo fixo evita que a pessoa suma em momentos aleatórios, quando o navegador decide espaçar os timers de abas em segundo plano.

## Configuração

| Variável | Padrão | O quê |
|---|---|---|
| `PRUMO_REALTIME_HEARTBEAT_INTERVAL` | `10s` | De quanto em quanto tempo cada aba avisa que continua aberta |
| `PRUMO_REALTIME_PRESENCE_TIMEOUT` | `30s` | Sem aviso por esse tempo, a pessoa deixa de aparecer |
| `PRUMO_REALTIME_DISCONNECT_GRACE` | `5s` | Quanto tempo uma aba que perdeu a conexão continua presente, para uma reconexão não piscar o avatar |
| `PRUMO_REALTIME_SWEEP_INTERVAL` | `5s` | De quanto em quanto tempo a presença vencida é removida |
| `PRUMO_REALTIME_SWEEPER_ENABLED` | `true` | Liga a remoção periódica |
| `PRUMO_REALTIME_MAX_STREAMS_PER_USER` | `10` | Conexões abertas por pessoa, somando os workspaces; acima disso, a mais antiga é fechada |
| `PRUMO_REALTIME_MAX_STREAMS_PER_WORKSPACE` | `500` | Conexões abertas por workspace; acima disso, a mais antiga é fechada |
| `PRUMO_REALTIME_KEEP_ALIVE_INTERVAL` | `15s` | De quanto em quanto tempo uma conexão parada recebe um comentário, para proxies não a cortarem |

**Quadro ao vivo** (`app.realtime.events`):

| Variável | Padrão | O quê |
|---|---|---|
| `PRUMO_REALTIME_EVENTS_BUFFER_SIZE` | `1000` | Eventos guardados por workspace, para reenviar a quem reconecta |
| `PRUMO_REALTIME_EVENTS_MAX_BUFFER_CHARS` | `1000000` | Caracteres guardados por workspace; vale o limite que chegar primeiro |
| `PRUMO_REALTIME_EVENTS_RETENTION` | `10m` | Por quanto tempo um evento fica guardado |
| `PRUMO_REALTIME_EVENTS_MAX_REPLAY` | `200` | Mais que isso perdido, a aba que reconecta recarrega o quadro em vez de receber os eventos |
| `PRUMO_REALTIME_EVENTS_MAX_EVENT_CHARS` | `32768` | Tamanho máximo de um evento; acima disso vai resumido ou como `board.changed` |
| `PRUMO_REALTIME_EVENTS_MAX_QUEUED_PER_STREAM` | `500` | Mensagens esperando numa conexão lenta; acima disso ela é fechada e a aba reconecta |
| `PRUMO_REALTIME_EVENTS_PRUNE_INTERVAL` | `1m` | De quanto em quanto tempo os eventos vencidos são descartados |

Com os padrões, um workspace guarda no máximo uns 1 milhão de caracteres de eventos, por mais que alguém publique.

As propriedades ficam em `app.realtime` (`application.yaml`).

## Operação

- **Proxy reverso.** Na frente do Next ou do backend, o proxy precisa repassar `text/event-stream` sem bufferizar nem comprimir, e com timeout de leitura maior que o keep-alive (15 s). O route handler já manda `X-Accel-Buffering: no` (nginx) e `Cache-Control: no-cache, no-transform`. No nginx, por exemplo: `proxy_buffering off; proxy_read_timeout 1h;`.
- **Limite de conexões do navegador.** Em HTTP/1.1, o navegador abre no máximo cerca de 6 conexões por origem, e cada aba num workspace usa uma o tempo todo. Com muitas abas abertas no mesmo navegador, as outras requisições podem esperar. Em HTTP/2 (o comum atrás de um proxy com HTTPS) o limite é bem maior.
- **Uma conexão por aba.** Cada aba abre a sua; compartilhar uma conexão entre as abas do mesmo navegador (uma aba líder repassando às outras) ficou para uma história própria. Em HTTP/2 isso pesa pouco.
- **Uma instância só.** As conexões, a presença e o log de eventos do quadro ficam na memória do backend. Com mais de uma instância, cada uma só veria as abas conectadas nela, e cada uma teria suas próprias versões. A v1 roda com uma réplica só (veja [Uma réplica só](../README.md#uma-réplica-só), no README). Depois dela, o caminho é compartilhar o registro por PostgreSQL `LISTEN/NOTIFY` atrás das mesmas portas; nada fora do adaptador muda.
- **Canal fora do ar.** Se o canal cair, as abas tentam reconectar em segundo plano, com espera crescente. Quem usa não vê erro: só deixa de ver os dados ao vivo até a conexão voltar. Ao voltar, o quadro recebe o que perdeu ou recarrega sozinho.
- **Reinício do backend.** O log de eventos não sobrevive a um reinício: a época muda, e toda aba que reconecta recarrega o quadro uma vez.

## Testes

| Teste | O que garante |
|---|---|
| `WorkspacePresenceTest` | O modelo de presença: entrar, várias abas como uma pessoa, "vendo" como união, expiração por timeout e por carência, remoção, limites |
| `PresencesTest`, `OpenRealtimeChannelServiceTest` | Os casos de uso: quem chega, o que vê e quem sai é avisado a todos menos à própria pessoa; snapshot sem a própria pessoa; 404 para quem não é membro; heartbeat acima do limite ignorado antes de qualquer leitura |
| `InMemoryPresenceRegistryTest`, `SseEmitterRegistryTest` | Concorrência (muitas abas ao mesmo tempo entram uma vez só, o limite de heartbeats nunca é ultrapassado), contadores que não se acumulam, limites de conexões e fechamento por pessoa |
| `RealtimeControllerTest`, `PresenceControllerTest` | Rotas: validação do `sessionId`, do `epoch` e do `since` (juntos, sem eco do valor) e da chave da história, chave em maiúsculas, a pessoa é sempre quem chama, 401 sem token com validade |
| `RealtimeIT` | HTTP de verdade (porta aleatória, cliente lendo o stream), com a cadeia de segurança e o dispatch assíncrono: snapshot ao conectar, `presence.joined` chega ao outro, ninguém vê a si mesmo, quem não é membro recebe 404, a conexão do removido fecha e os outros recebem `presence.left`, a presença some sem heartbeat e após a carência de uma aba fechada, a conexão fecha quando o token vence, uma história criada chega ao outro membro com a versão seguinte à do quadro e o `origin` da aba que a criou, e quem reconecta com `since` recebe o `workspace.sync` e os eventos perdidos, ou `resync` com outra época |
| `board-events.test` | As regras de ordem (aplica a seguinte, descarta repetidas e antigas, recarrega em buraco e em outra época), o move com `afterStoryId` sem duplicar card, a história buscada que não sobrescreve uma mais nova, progresso, comentários no escopo certo e `mine` |
| `BoardView.live.test`, `Comments.live.test`, `Subtasks.test` | O quadro com o canal: move sem requisição, criada e editada buscadas uma vez, repetidas ignoradas, recarga em buraco e em outra época, a própria mudança ignorada e a de outra aba da mesma pessoa aplicada, progresso, `board.changed`, eventos segurados durante o arrasto, história aberta excluída por outra pessoa, aba escondida por muito tempo que recarrega ao voltar, reconexão com reenvio e com `resync`, o quadro sem canal; comentários sem tocar no rascunho nem no editor, editor fechado quando o comentário some, lista relida quando o comentário vem sem texto; subtarefas relidas só para a própria história |
| `proxy.test`, `client.test` | O id da aba vai em toda mudança enquanto há canal, e o proxy repassa só esse cabeçalho, só se for UUID e nunca em leituras |
| `LiveBoardEventsTest`, `WorkspaceEventsTest` | Cada tipo de mudança publica o evento certo, como última instrução e nada num caminho que falha; `afterStoryId` do move; progresso da subtarefa; comentário com e sem o texto; a regra de mais de 20 histórias; quem sai só é anunciado depois de ter as conexões fechadas |
| `LiveBoardPublishersTest` | Toda classe que escreve histórias, subtarefas ou comentários publica no quadro ao vivo (ou está na lista de exceções) |
| `RealtimeIT` (dois clientes), `WorkspaceEventsTest` | Dois clientes movendo ao mesmo tempo por `PUT .../move` veem as mesmas versões na mesma ordem, cada evento com o `origin` e o autor da aba que o fez, e aplicar os eventos termina na ordem do banco; a vizinha do move é a de quando o evento ganha a versão, com o `afterStoryId` do move quando não dá para ler; quem foi removido não recebe mais nada e não reconecta |
| `InMemoryWorkspaceEventLogTest` | Versões crescentes por workspace com o cabeçalho comum, publicações concorrentes sem intercalar e na ordem, payload tardio montado sob o lock na ordem das versões, `origin` só com UUID válido e nunca em mudanças do GitHub, limites de tamanho, de buffer e de retenção; ao conectar, snapshot, `workspace.sync` e reenvio nessa ordem, `resync` (outra época, posição à frente, buffer estourado, mais que `maxReplay`) e um evento publicado durante a conexão chegando depois do reenvio |
| `RealtimeProvider.test`, `sse.test`, `backoff.test`, `route.test` | Reconexão com espera crescente e com a posição do quadro naquele momento, parada em 403/404, nova tentativa única em 401, leitura do SSE, e o route handler repassando o stream com os cabeçalhos certos e só uma posição bem formada |
| `ConnectionStatus.test`, `BoardView.live.test` | Os três estados do indicador, nada na tela nem anunciado numa queda curta, anúncio da queda longa e da volta, offline quando o servidor recusa, pt; aviso de quadro desatualizado depois de 5 s fora, que some depois do `workspace.sync`, e nenhum aviso quando o canal nunca abriu |
| `presence.test` (lib e componentes) | Estado a partir das mensagens, tempo do heartbeat (na hora, a cada 10 s, ao trocar de história, ao reabrir o canal e ao voltar a aba; aba escondida por 2 min para de avisar), avatares na barra do topo de qualquer tela do workspace, "+N" acessível, indicadores no card e na história, pt e en, movimento reduzido, e o app funcionando sem o canal |
| `StoryMergeTest` | A mesclagem em três vias, campo a campo (título, descrição, prioridade, pontos, rótulos, critérios): só o outro mudou, só eu mudei, a mesma mudança dos dois, mudanças diferentes (conflito com os três valores), vários campos de uma vez, e a lista de critérios como um campo só |
| `StoryServicesTest`, `SubtaskWorkflowTest` | Edição da versão atual aplicada e publicada com a nova versão; de versão antiga sem `base` recusada sem gravar nada; com `base`, mesclada e só os campos mudados no histórico e no evento; conflito de campo recusado com os três valores; mesclagem que não acrescenta nada não grava; corrida na gravação refeita sobre a história relida; ids de critério preservados; a automação do quadro relê e repete o movimento até 3 vezes |
| `BoardAndStoryPersistenceIT` | Contra o PostgreSQL de verdade: a versão começa em 0 e cresce a cada gravação, gravar de uma versão antiga falha antes de tocar nos rótulos e no checklist, e desatribuir os itens de um membro também incrementa a versão |
| `StoryVersionIT` | HTTP de verdade com a cadeia de segurança: versão obrigatória (400), 409 `STORY_VERSION_CONFLICT` com a história atual sem gravar nada, duas pessoas em campos diferentes mantendo as duas mudanças, o mesmo campo recusado com os valores, o histórico só com os campos aplicados, **duas edições no mesmo instante** (campos diferentes: as duas valem e a versão cresce 2; o mesmo campo: uma vale e a outra recebe 409) e o heartbeat com `editing` (ignorado para leitor, 400 para campo inválido) |
| `StoryControllerTest` | `version` e `base` validados, repassados ao caso de uso, e o corpo do 409 (código, `currentVersion`, `current`, `conflicts`) |
| `WorkspacePresenceTest`, `PresencesTest`, `PresenceControllerTest` | `editing`: a soma dos campos das abas, só com história aberta, só para quem edita, `presence.editing` para os outros e some com a aba que expira; só `title` ou `description` |
| `story-edit.test`, `text-diff.test` | O formulário acompanhando as mudanças dos outros (campo só deles é substituído, o mesmo campo dos dois mantém o texto e a versão), a resolução por campo e a diferença por linha |
| `StoryDrawer.test`, `ConflictDialog.test`, `StoryDrawer.presence.test`, `BoardView.live.test` | O drawer enviando `version` e `base`, mantendo o digitado num 409, o diálogo de conflito (diferenças, escolher, combinar à mão, copiar, voltar sem perder nada), o aviso de edição de outra pessoa e a reivindicação do campo com a regra dos 60 s, e o quadro inteiro: edição de outro campo absorvida e mesmo campo levando ao diálogo |

## Backlog da v2

O que ficou de fora da v1 do quadro ao vivo, no formato que a aba "Markdown" do "Criar história" aceita (um bloco por história). Cada uma tem o gatilho que a puxa para a frente. O conflito em edições simultâneas e o "quem está editando o quê" foram entregues no PRU-60 (veja [Edição simultânea](#edição-simultânea)) e não se repetem aqui.

````markdown
# Log de eventos do quadro ao vivo que sobrevive a reinícios

- **Priority:** Medium
- **Points:** 5
- **Labels:** cowork, v2, backend

## Description

Como membro de um workspace, quero que meu quadro continue ao vivo depois de um deploy ou reinício do backend, para que eu não precise recarregar o quadro inteiro toda vez que o servidor reinicia.

Hoje o log de eventos vive na memória e nasce com uma época nova a cada início, então todas as abas recarregam o quadro uma vez depois de cada reinício. Guardar o log (Postgres, numa tabela `workspace_events` com poda por retenção, ou Redis) mantém a época e as versões entre reinícios. Gatilho: reinícios frequentes ou quadros grandes demais para recarregar.

## Acceptance criteria

- [ ] A época e a versão de cada workspace continuam depois de reiniciar o backend
- [ ] Uma aba que reconecta depois de um reinício recebe os eventos que perdeu, sem recarregar o quadro
- [ ] O log respeita o mesmo limite de tamanho, de retenção e de reenvio da v1, agora em disco
- [ ] Publicar continua sob o sequenciador do workspace e na ordem das versões
- [ ] Os testes de ordem, reenvio e `resync` da v1 passam contra o novo log

## Subtasks

- [ ] Escolher o armazenamento (Postgres ou Redis)
  Comparar custo de escrita sob o lock do workspace, poda por retenção e operação. Registrar a decisão em `docs/cowork.md`.
- [ ] Implementar o adaptador do `WorkspaceEventPort` com o log persistente
  Época e versão por workspace sobrevivem ao reinício; mesmos limites de buffer, caracteres e retenção da v1.
- [ ] Reenviar eventos depois de um reinício
  O `join` lê do log persistente em vez da memória; `resync` só quando o buffer não cobre o buraco.
- [ ] Rodar os testes de ordem, reenvio e `resync` contra o novo log
- [ ] Atualizar a documentação (remover "o log não sobrevive a um reinício")
````

````markdown
# Quadro ao vivo com várias instâncias do backend

- **Priority:** Medium
- **Points:** 8
- **Labels:** cowork, v2, backend, infra

## Description

Como membro de um workspace, quero que o quadro ao vivo funcione igual com várias instâncias do backend, para que o app possa crescer sem que cada pessoa só veja quem está conectado na mesma instância.

Hoje o log de eventos, as conexões e a presença ficam na memória de uma instância: com duas, cada uma só entrega a quem está conectado nela e cada uma teria versões próprias. Pôr um meio compartilhado atrás das mesmas portas (`WorkspaceEventPort`, `RealtimePublisherPort`, `PresenceRegistryPort`): PostgreSQL, com a versão numa tabela e `LISTEN/NOTIFY` para distribuir, sem um serviço novo para operar. Gatilho: a segunda instância do backend.

## Acceptance criteria

- [ ] Uma mudança feita numa instância chega às abas conectadas nas outras, na ordem das versões
- [ ] A versão de um workspace é única entre as instâncias e cresce sem buracos
- [ ] A presença de quem está conectado em qualquer instância aparece para todos
- [ ] O contrato com o front (cabeçalho dos eventos, `workspace.sync`, reenvio) não muda
- [ ] Um teste de integração com duas instâncias confirma a ordem e o reenvio entre elas
- [ ] A documentação deixa de listar "uma instância só" como limite

## Subtasks

- [ ] Desenhar a versão e a distribuição no PostgreSQL
  Versão única por workspace entre instâncias e eventos distribuídos por `LISTEN/NOTIFY`, lembrando do limite de 8000 bytes por aviso. Registrar a decisão em `docs/cowork.md`.
- [ ] Implementar o `WorkspaceEventPort` compartilhado
  Sequenciador entre instâncias, com o mesmo contrato de versão e época.
- [ ] Distribuir as mensagens de presença e dos eventos entre as instâncias
  Implementação compartilhada de `RealtimePublisherPort` e `PresenceRegistryPort`.
- [ ] Teste de integração com duas instâncias
  Ordem, reenvio na reconexão e presença entre elas.
- [ ] Atualizar a documentação e a seção de operação
````

````markdown
# Ordem estável quando duas histórias vão para a mesma posição ao mesmo tempo

- **Priority:** Low
- **Points:** 3
- **Labels:** cowork, v2, backend

## Description

Como membro de um workspace, quero que o card que soltei fique na posição em que o soltei, mesmo que um colega solte outro na mesma posição ao mesmo tempo, para que a ordem da coluna seja previsível.

Hoje dois moves simultâneos para a mesma posição calculam o rank a partir da mesma leitura da coluna e podem gravar o mesmo rank. A ordem continua determinística (rank, depois id) e os eventos refletem a ordem do banco, mas a posição final pode não ser a que cada pessoa viu ao soltar. Serializar a escolha do rank por coluna (transação com trava na coluna, ou nova tentativa quando o rank colide) para que cada move ocupe uma posição própria.

## Acceptance criteria

- [ ] Dois moves simultâneos para a mesma posição terminam com ranks diferentes
- [ ] A ordem final é a da ordem em que os moves foram gravados
- [ ] Um teste de integração com moves concorrentes confirma ranks únicos na coluna
- [ ] O tempo de um move não passa de forma perceptível do atual

## Subtasks

- [ ] Escolher a estratégia (trava na coluna ou nova tentativa)
  Medir o custo no `MoveStoryService` e registrar a decisão.
- [ ] Implementar a escolha de rank sem colisão
  Ranks únicos por coluna, inclusive no rebalanceamento.
- [ ] Teste de integração com moves concorrentes para a mesma posição
- [ ] Atualizar `docs/cowork.md` (remover a ressalva do rank igual)
````
