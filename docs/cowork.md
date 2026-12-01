# Cowork: tempo real no workspace

Cowork é o que o Prumo mostra ao vivo enquanto a equipe trabalha. A primeira peça é o **canal de tempo real** de cada workspace: uma conexão aberta do servidor para cada aba, por onde chegam as mensagens do workspace. Presença (quem está online e quem está vendo cada história), quadro ao vivo e edição simultânea usam esse mesmo canal.

## O canal

- **Um canal por workspace.** Cada aba aberta num workspace tem uma conexão com o canal dele. Uma mensagem publicada num workspace só chega a quem está nele.
- **Só membros.** Conectar exige a permissão `VIEW` (qualquer papel). Quem não é membro recebe **404**, como em qualquer rota do workspace, e nenhuma conexão é aberta. A participação é conferida no banco a cada conexão, sem cache.
- **Saiu, desconectou.** Quem sai do workspace ou é removido tem as conexões dele naquele workspace fechadas na hora, não quando o token vencer.
- **Snapshot a cada conexão.** A primeira mensagem de toda conexão (e de toda reconexão) é um `presence.snapshot` com o estado atual. O que aconteceu enquanto a aba estava desconectada não é reenviado: o snapshot já traz o estado certo.
- **A conexão fecha quando o token vence.** O servidor lê a validade do token uma vez, ao conectar, e fecha a conexão nessa hora. A aba reconecta pelo front, que renova a sessão antes (`src/proxy.ts`). Assim, uma conexão nunca dura mais que o token que a abriu.
- **Sem banco.** Nada do canal é gravado: tudo fica em memória e some quando o backend reinicia (as abas reconectam sozinhas).

## Presença

Quem está no workspace vê quem mais está online nele e qual história cada pessoa está vendo.

**Na tela:**

- **Na barra do topo**, em todas as telas do workspace (quadro, backlog, sprints, membros...), aparecem as fotos de quem mais está online, até 5. Passar o mouse ou focar uma foto mostra o nome. Acima de 5, um "+N" lista os outros nomes. Para leitores de tela, o grupo se anuncia como "3 pessoas online: Ana, Bruno e Carla". Se ninguém mais está online, nada aparece. Em telas de celular (até 36rem) as fotos ficam escondidas, por falta de espaço.
- **No card da história**, um olho com as fotos de quem está com ela aberta ("Ana está vendo esta história", no texto alternativo e ao passar o mouse).
- **Na história aberta**, uma linha "Ana também está vendo esta história" (ou "Ana e Bruno também estão...").
- As fotos usam a mesma cor de fundo da pessoa em todo o app, e as animações de entrada somem com "reduzir movimento" ligado no sistema.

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

## Arquitetura

```mermaid
sequenceDiagram
    participant B as Navegador (RealtimeProvider)
    participant N as Next (route handler /api/workspaces/{id}/realtime)
    participant C as RealtimeController
    participant U as OpenRealtimeChannelService
    participant R as SseEmitterRegistry

    B->>N: GET ?sessionId=… (cookie httpOnly)
    N->>C: GET /api/v1/workspaces/{id}/realtime (Bearer)
    C->>U: execute(usuário, workspace, sessão, validade do token)
    U->>U: WorkspaceAccess.require(VIEW) (404 para quem não é membro)
    U->>R: open(...) (RealtimeChannelPort)
    U->>R: send(snapshot)
    C->>R: emitter(stream)
    R-->>N: text/event-stream
    N-->>B: repassa byte a byte
    Note over R: casos de uso publicam por RealtimePublisherPort<br/>(broadcast, broadcast exceto alguém, para uma pessoa, fechar)
```

A presença em si fica no domínio (`WorkspacePresence`, sem framework), guardada pela porta `PresenceRegistryPort` (adaptador `InMemoryPresenceRegistry`, um lock por workspace). Os casos de uso `SendPresenceHeartbeat`, `DisconnectPresenceSession` (chamado pelo registro quando a última conexão de uma aba fecha) e `ExpirePresence` (rodado pelo `PresenceSweeper` a cada `PRUMO_REALTIME_SWEEP_INTERVAL`) compartilham o `Presences`, que muda o registro e avisa os outros. Sair ou ser removido do workspace passa pelo mesmo `Presences`.

**Por que SSE e não WebSocket.** As mensagens vão quase todas do servidor para o navegador. SSE é HTTP comum: passa pelo route handler do Next com o cookie httpOnly (o token nunca vai para o navegador nem para uma URL) e funciona com proxies que já atendem o app. Um route handler do Next não mantém um WebSocket. O que vai do navegador para o servidor (como o heartbeat de presença) é um `POST` comum.

**Por que o registro de conexões fica em `adapter/in/web/realtime`.** O `SseEmitterRegistry` guarda os `SseEmitter`, que são as respostas das requisições que o adaptador web recebeu. Ele implementa as portas de saída `RealtimeChannelPort` e `RealtimePublisherPort`, e o controller pega com ele o emitter da conexão que o caso de uso abriu. Se ficasse em `adapter/out`, o controller dependeria de um adaptador de saída, o que a FF-ADP-01 proíbe; e o controller também não pode falar com a implementação de um caso de uso (FF-ADP-03). A autorização continua no caso de uso (`WorkspaceAccess`), e o controller não conhece permissões (FF-ADP-04).

**Por que um route handler próprio.** O proxy genérico `/api/workspaces/{id}/[...path]` lê a resposta inteira como JSON antes de repassar. O canal tem um route handler só dele, que roda em Node, nunca é cacheado (`dynamic = "force-dynamic"`) e repassa o corpo do backend enquanto ele chega. Fechar a aba cancela a requisição, e o cancelamento fecha a conexão com o backend.

## Mensagens

Cada evento SSE traz um JSON `{ "type": "...", "payload": {...} }` no campo `data`. Linhas de comentário (`:keep-alive`) só mantêm a conexão viva.

| `type` | Quando | `payload` |
|---|---|---|
| `presence.snapshot` | Primeira mensagem de toda conexão | `{ "members": [{ "userId", "name", "avatarUrl", "viewing": ["PRU-1"] }] }`: todos online, menos quem recebe |
| `presence.joined` | Alguém ficou online no workspace | `{ "userId", "name", "avatarUrl", "viewing": [...] }` |
| `presence.left` | A última aba de alguém sumiu, ou a pessoa saiu do workspace | `{ "userId" }` |
| `presence.viewing` | As histórias abertas por alguém mudaram | `{ "userId", "viewing": [...] }` |

As mensagens sobre uma pessoa vão para todos do workspace menos ela.

Nas mensagens só vai o que todo membro já vê: id, nome e foto da pessoa e a chave da história aberta. Nunca e-mail, nunca papel.

## Rotas

| Rota | O quê |
|---|---|
| `GET /api/v1/workspaces/{id}/realtime?sessionId={uuid}` | Abre a conexão (`text/event-stream`). `VIEW`; 404 para quem não é membro; 401 sem token. `sessionId` identifica a aba: uma nova conexão da mesma aba substitui a anterior |
| `POST /api/v1/workspaces/{id}/presence/heartbeat` | Corpo `{ "sessionId": "<uuid>", "storyKey": "PRU-1" \| null }`, responde 204. `VIEW`; 404 para quem não é membro; 400 se `sessionId` não for UUID ou `storyKey` não tiver o formato de uma chave (`ABC-123`) |

No front, a aba conecta por `GET /api/workspaces/{id}/realtime?sessionId={uuid}`, que repassa a conexão com o token do cookie, e manda o heartbeat por `POST /api/workspaces/{id}/presence/heartbeat`, pelo proxy comum.

## No front

O `RealtimeProvider` (em `src/lib/realtime`) abre a conexão de cada aba enquanto ela está num workspace.

- **Reconexão sozinha**, com espera exponencial e aleatória (de 1 s até 30 s), para as abas não voltarem todas no mesmo instante. Uma conexão que durou pelo menos 10 s zera a espera.
- **401:** tenta de novo uma vez, na hora; a requisição passa pelo `src/proxy.ts`, que renova a sessão. Se vier 401 de novo, para.
- **403 ou 404:** para de vez.
- **Sem canal, tudo funciona.** Se a conexão nunca abrir, o quadro e o resto funcionam como antes, sem erro na tela; só não há dados ao vivo. O estado da conexão é exposto (`useRealtimeStatus()`), mas por enquanto não aparece na tela.
- **API:** `useRealtime(type, handler)` recebe as mensagens de um tipo; `useRealtimeStatus()` dá o estado (`connecting`, `open`, `reconnecting`, `closed`); `useRealtimeSession()` dá o id da aba.
- **Presença:**
  - O `PresenceProvider` monta a lista de quem está online a partir do snapshot e das mensagens `presence.*`, e manda o heartbeat da aba:
    - a cada 10 s;
    - na hora em que a história aberta muda (o parâmetro `?story=` da URL);
    - quando o canal (re)abre;
    - quando a aba volta a ficar visível.
  - Se o canal fechar de vez, ou ficar mais de 30 s tentando reconectar, a lista é esvaziada, para não mostrar presença velha.
  - `usePresence()` dá `others` (todos os outros online) e `viewersOf(chave)` (quem está com uma história aberta).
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

As propriedades ficam em `app.realtime` (`application.yaml`).

## Operação

- **Proxy reverso.** Na frente do Next ou do backend, o proxy precisa repassar `text/event-stream` sem bufferizar nem comprimir, e com timeout de leitura maior que o keep-alive (15 s). O route handler já manda `X-Accel-Buffering: no` (nginx) e `Cache-Control: no-cache, no-transform`. No nginx, por exemplo: `proxy_buffering off; proxy_read_timeout 1h;`.
- **Limite de conexões do navegador.** Em HTTP/1.1, o navegador abre no máximo cerca de 6 conexões por origem, e cada aba num workspace usa uma o tempo todo. Com muitas abas abertas no mesmo navegador, as outras requisições podem esperar. Em HTTP/2 (o comum atrás de um proxy com HTTPS) o limite é bem maior.
- **Uma conexão por aba.** Cada aba abre a sua; compartilhar uma conexão entre as abas do mesmo navegador (uma aba líder repassando às outras) ficou para uma história própria. Em HTTP/2 isso pesa pouco.
- **Uma instância só.** As conexões e a presença ficam na memória do backend. Com mais de uma instância, cada uma só veria as abas conectadas nela. Para escalar, o registro precisa de um meio compartilhado (Redis pub/sub, por exemplo) atrás das mesmas portas; nada fora do adaptador muda.
- **Canal fora do ar.** Se o canal cair, as abas tentam reconectar em segundo plano, com espera crescente. Quem usa não vê erro: só deixa de ver os dados ao vivo até a conexão voltar.

## Testes

| Teste | O que garante |
|---|---|
| `WorkspacePresenceTest` | O modelo de presença: entrar, várias abas como uma pessoa, "vendo" como união, expiração por timeout e por carência, remoção, limites |
| `PresencesTest`, `OpenRealtimeChannelServiceTest` | Os casos de uso: quem chega, o que vê e quem sai é avisado a todos menos à própria pessoa; snapshot sem a própria pessoa; 404 para quem não é membro; heartbeat acima do limite ignorado antes de qualquer leitura |
| `InMemoryPresenceRegistryTest`, `SseEmitterRegistryTest` | Concorrência (muitas abas ao mesmo tempo entram uma vez só, o limite de heartbeats nunca é ultrapassado), contadores que não se acumulam, limites de conexões e fechamento por pessoa |
| `RealtimeControllerTest`, `PresenceControllerTest` | Rotas: validação do `sessionId` e da chave da história, chave em maiúsculas, a pessoa é sempre quem chama, 401 sem token com validade |
| `RealtimeIT` | HTTP de verdade (porta aleatória, cliente lendo o stream), com a cadeia de segurança e o dispatch assíncrono: snapshot ao conectar, `presence.joined` chega ao outro, ninguém vê a si mesmo, quem não é membro recebe 404, a conexão do removido fecha e os outros recebem `presence.left`, a presença some sem heartbeat e após a carência de uma aba fechada, e a conexão fecha quando o token vence |
| `RealtimeProvider.test`, `sse.test`, `backoff.test`, `route.test` | Reconexão com espera crescente, parada em 403/404, nova tentativa única em 401, leitura do SSE, e o route handler repassando o stream com os cabeçalhos certos |
| `presence.test` (lib e componentes) | Estado a partir das mensagens, tempo do heartbeat (na hora, a cada 10 s, ao trocar de história, ao reabrir o canal e ao voltar a aba; aba escondida por 2 min para de avisar), avatares na barra do topo de qualquer tela do workspace, "+N" acessível, indicadores no card e na história, pt e en, movimento reduzido, e o app funcionando sem o canal |
