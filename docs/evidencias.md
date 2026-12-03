# Evidências

Uma **evidência** é uma imagem (um print, por exemplo) anexada a uma história para mostrar que o trabalho foi feito. Ela pode ficar solta na história ou ligada a um dos critérios de aceite.

Este guia é para quem usa e para quem hospeda o Prumo. A arquitetura do armazenamento e o passo a passo para criar um novo driver estão em [storage-de-evidencias.md](storage-de-evidencias.md).

## Sumário

- [Como usar](#como-usar)
- [Limites](#limites)
- [Conversão para WebP](#conversão-para-webp)
- [Configuração](#configuração)
- [Docker](#docker)
- [Backup e restauração](#backup-e-restauração)
- [Manutenção noturna](#manutenção-noturna)
- [Limitações do driver de disco](#limitações-do-driver-de-disco)
- [Guardar num bucket S3](#guardar-num-bucket-s3)
- [Segurança](#segurança)
- [O que ainda não existe](#o-que-ainda-não-existe)

## Como usar

Na interface, abra a história no quadro ou no backlog. A seção **Evidências** fica logo acima dos comentários:

- **Enviar:** clique em *Adicionar imagens*, arraste arquivos para a área tracejada ou cole um print com Ctrl+V (Cmd+V no Mac). Colar dentro de um campo de texto não envia nada, para não atrapalhar quem está escrevendo. Dá para enviar várias imagens de uma vez.
- **Ver:** as miniaturas abrem a imagem ampliada, com autor, data e tamanho. As setas (na tela ou no teclado) passam para a anterior e a próxima, e *Abrir original* abre a imagem numa aba.
- **Baixar:** o ícone de download, ao lado de *Abrir original*, salva a imagem com um nome legível (`PRU-12-evidencia-2.webp`: chave da história, posição e a extensão do tipo real do arquivo). O front pede o arquivo como anexo (`?download=<nome>` na rota do front, que só aceita letras, números, `.`, `_` e `-`). Com o storage S3, que responde com redirecionamento para uma URL assinada, o próprio front busca o arquivo nessa URL (sem o token) e o entrega como anexo, já que o navegador ignora o pedido de download para arquivos de outro domínio.
- **Ligar a um critério de aceite:** na imagem ampliada, escolha o critério em *Comprova o critério de aceite*. A miniatura passa a mostrar o texto do critério. *Nenhum* desfaz o vínculo. Só aparecem os critérios já salvos na história.
- **Remover:** na imagem ampliada, o ícone de lixeira aparece para quem enviou e para donos e admins do workspace. A confirmação aparece dentro da própria janela da imagem.

### Evidências em subtarefas

A página da subtarefa tem a mesma seção **Evidências**, que mostra só as imagens daquela subtarefa. Elas também aparecem na história, identificadas com a chave da subtarefa, e a imagem ampliada leva até ela. Os critérios de aceite disponíveis são os da história.

Excluir a subtarefa **não apaga** as evidências: elas continuam na história, sem a identificação.

<table>
  <tr>
    <td width="50%">
      <img src="imagens/evidencias-galeria.png" alt="Seção Evidências de uma história, com o botão Adicionar imagens, a área para arrastar ou colar prints e três miniaturas">
      <p align="center"><sub><b>Galeria</b>: arraste, cole um print ou escolha arquivos; as miniaturas ficam logo abaixo.</sub></p>
    </td>
    <td width="50%">
      <img src="imagens/evidencia-ampliada.png" alt="Evidência ampliada mostrando um print do quadro, com autor, data, tamanho, setas de navegação, Abrir original, lixeira e o seletor Comprova o critério de aceite">
      <p align="center"><sub><b>Imagem ampliada</b>: autor, data e tamanho, navegação, remoção e o vínculo com um critério de aceite.</sub></p>
    </td>
  </tr>
</table>

As imagens chegam ao navegador pelo front (`/api/workspaces/{id}/evidences/{evidenceId}/content`), que repassa o token da sessão ao backend. O token nunca fica exposto à página.

Pela API (todas as rotas exigem o token de acesso):

| Ação | Rota |
|---|---|
| Enviar uma imagem | `POST /api/v1/workspaces/{id}/stories/{key}/evidences` (`multipart/form-data`, campo `file`) |
| Listar as evidências da história, com as das subtarefas | `GET /api/v1/workspaces/{id}/stories/{key}/evidences` |
| Enviar uma imagem a uma subtarefa | `POST /api/v1/workspaces/{id}/subtasks/{key}/evidences` |
| Listar as evidências da subtarefa | `GET /api/v1/workspaces/{id}/subtasks/{key}/evidences` |
| Consultar uma evidência | `GET /api/v1/workspaces/{id}/evidences/{evidenceId}` |
| Baixar a imagem | `GET /api/v1/workspaces/{id}/evidences/{evidenceId}/content` |
| Ligar a um critério de aceite | `PUT /api/v1/workspaces/{id}/evidences/{evidenceId}/criterion` com `{"criterionId": "..."}` |
| Desfazer o vínculo | `DELETE /api/v1/workspaces/{id}/evidences/{evidenceId}/criterion` |
| Remover | `DELETE /api/v1/workspaces/{id}/evidences/{evidenceId}` |

Exemplo com `curl`:

```shell
curl -H "Authorization: Bearer $TOKEN" \
  -F "file=@print.png" \
  http://localhost:8080/api/v1/workspaces/$WORKSPACE/stories/PRU-1/evidences
```

A resposta traz `subtaskKey`, nulo quando a imagem foi anexada à própria história.

No envio, o parâmetro opcional `criterionId` (`...?criterionId=<id>`) já liga a imagem a um critério.

Quem pode o quê:

- **Ver, enviar e baixar:** qualquer membro do workspace, a mesma regra da história.
- **Ligar e desligar de um critério:** qualquer membro, como acontece ao marcar um critério como feito.
- **Remover:** quem enviou, ou um dono ou admin do workspace. Os outros membros recebem 403. O histórico registra quem removeu.
- Quem não é membro recebe 404, sem descobrir que o workspace ou a evidência existem.

Excluir a história apaga as evidências dela, os registros e os arquivos.

### Histórico

O histórico de atividade da história registra quem e quando:

- anexou uma imagem (com o critério, se ela já nasceu ligada a um);
- removeu uma imagem;
- ligou uma evidência a um critério, ou desligou dela.

Repetir o mesmo vínculo não gera uma nova entrada. Quando um critério sai da história, o histórico mostra a edição dos critérios, e as evidências ligadas a ele ficam sem vínculo, sem uma entrada a mais para cada uma.

### Vínculo com critérios de aceite

- Uma evidência fica ligada a **no máximo um** critério, ou a nenhum (vale para a história toda).
- O critério precisa ser **da mesma história** da evidência. Um critério de outra história, ou que não existe, dá 404.
- **Quando um critério é removido da história**, as evidências ligadas a ele não são apagadas: elas continuam na história, sem vínculo. Editar o texto do critério ou marcá-lo como feito mantém o vínculo.

## Limites

| | Padrão | Como mudar |
|---|---|---|
| Tamanho máximo por arquivo | 10 MB | `PRUMO_STORAGE_MAX_FILE_SIZE` |
| Tipos aceitos | PNG, JPEG e WebP | fixo |

- Arquivo grande demais: **413**, com `"code": "TOO_LARGE"` na resposta.
- Arquivo que não é uma dessas imagens: **415**, com `"code": "UNSUPPORTED_TYPE"`.

O tipo é descoberto pelo **conteúdo** do arquivo, não pelo nome nem pelo `Content-Type` enviado. Um texto renomeado para `.png` é recusado.

## Conversão para WebP

Para ocupar menos espaço no volume, as imagens são convertidas para WebP **antes de salvar**:

| Chega como | Vira | Por quê |
|---|---|---|
| PNG (prints) | WebP **sem perdas** | Cada pixel é mantido, então texto pequeno continua nítido. Prints costumam ficar bem menores. |
| JPEG (fotos) | WebP **com perdas**, qualidade 0,85 | O JPEG já tem perdas; o WebP chega à mesma aparência com bem menos bytes. |
| WebP | não muda | Já está no formato. |

Regras:

- **Só converte se ficar menor.** Se o WebP sair maior que o original, o original é guardado.
- **Qualquer falha guarda o original.** Uma imagem que não decodifica, um formato interno raro ou um erro da biblioteca não recusam o envio: o arquivo é salvo como chegou, e o log registra um aviso.
- **JPEG girado pelo EXIF fica como chegou.** Fotos de celular costumam guardar a rotação num campo EXIF que o navegador respeita, mas que a conversão perderia. Essas fotos não são convertidas, para não aparecerem deitadas.
- **Metadados saem.** O WebP gerado não leva o EXIF do original (modelo da câmera, localização GPS).
- **Tamanho e SHA-256 são do arquivo guardado**, não do enviado. O tipo e a extensão também passam a ser `image/webp` e `.webp`.
- **Imagens enormes não são convertidas.** Acima de 20 megapixels (mais que um print de tela 5K), a imagem é guardada como chegou, sem ser decodificada. Isso protege contra "bombas" de imagem: um PNG pequeno que se expande para gigabytes de pixels.

Memória: decodificar uma imagem ocupa cerca de 4 bytes por pixel, mais a cópia entregue ao codificador. Uma imagem no limite de 20 MP usa algumas centenas de MB por um instante. Por isso só uma conversão roda por vez (as outras esperam). Se o container tiver pouca memória, baixe `PRUMO_STORAGE_WEBP_MAX_PIXELS`. Se quiser mais conversões simultâneas, suba `PRUMO_STORAGE_WEBP_CONCURRENCY` junto com a memória.

A conversão usa a biblioteca [webp-imageio](https://github.com/usefulness/webp-imageio), que já traz o libwebp compilado para Linux (x86_64 e arm64), macOS e Windows. Não é preciso instalar nada, nem no Docker nem no desenvolvimento. O Java 25 exige a flag `--enable-native-access=ALL-UNNAMED` para liberar o código nativo; sem ela, mostra um aviso (e versões futuras vão recusar). Ela já está na imagem Docker, no `./mvnw spring-boot:run`, nos testes do Maven e no manifesto do jar (`java -jar`). **Rodando pela IDE**, acrescente `--enable-native-access=ALL-UNNAMED` nas *VM options* da configuração de execução.

As evidências enviadas antes da conversão existir são convertidas na [manutenção noturna](#manutenção-noturna), com as mesmas regras. O registro passa a apontar para o WebP e o arquivo original é apagado. O vínculo com o critério, o autor e a data continuam os mesmos.

## Configuração

Todas as propriedades ficam em `app.storage` (`application.yaml`) e podem ser trocadas por variável de ambiente.

| Propriedade | Variável de ambiente | Padrão | Para que serve |
|---|---|---|---|
| `app.storage.driver` | `PRUMO_STORAGE_DRIVER` | `local` | Qual storage usar: `local` (disco) ou `s3` (bucket S3 compatível; as propriedades `app.storage.s3.*` estão em [storage-de-evidencias.md](storage-de-evidencias.md#configuração)). |
| `app.storage.root` | `PRUMO_STORAGE_ROOT` | `./data/evidencias` (no Docker: `/data/evidencias`) | Pasta do driver `local`. Um caminho relativo parte da pasta em que o app roda. |
| `app.storage.max-file-size` | `PRUMO_STORAGE_MAX_FILE_SIZE` | `10MB` | Maior arquivo aceito. Aceita `KB`, `MB` e `GB`. |
| `app.storage.signed-url-ttl` | `PRUMO_STORAGE_SIGNED_URL_TTL` | `5m` | Validade da URL temporária de download, para drivers que a oferecem (o `s3`). O `local` ignora. |
| `app.storage.webp.enabled` | `PRUMO_STORAGE_WEBP_ENABLED` | `true` | Converte PNG e JPEG para WebP antes de salvar. `false` guarda tudo como chegou. |
| `app.storage.webp.quality` | `PRUMO_STORAGE_WEBP_QUALITY` | `0.85` | Qualidade do WebP com perdas usado para JPEG, de 0 a 1. O PNG é sempre convertido sem perdas. |
| `app.storage.webp.max-pixels` | `PRUMO_STORAGE_WEBP_MAX_PIXELS` | `20000000` | Imagens com mais pixels são guardadas sem conversão (e sem serem decodificadas). |
| `app.storage.webp.concurrency` | `PRUMO_STORAGE_WEBP_CONCURRENCY` | `1` | Quantas conversões rodam ao mesmo tempo. |
| `app.storage.webp.convert-stored` | `PRUMO_STORAGE_WEBP_CONVERT_STORED` | `true` | Converte na [manutenção noturna](#manutenção-noturna) as evidências guardadas antes da conversão existir. Só roda com `webp.enabled` ligado. |
| `app.storage.cleanup.enabled` | `PRUMO_STORAGE_CLEANUP_ENABLED` | `true` | Liga a [limpeza de arquivos órfãos](#limpeza-de-arquivos-órfãos) na manutenção noturna. |
| `app.storage.cleanup.grace` | `PRUMO_STORAGE_CLEANUP_GRACE` | `1d` | Arquivos mais novos que isso nunca são apagados pela limpeza. |
| `app.storage.maintenance.cron` | `PRUMO_STORAGE_MAINTENANCE_CRON` | `0 30 3 * * *` | Quando a manutenção noturna roda (cron do Spring, com segundos). O padrão é todo dia às 3h30. |
| `app.storage.maintenance.time-zone` | `PRUMO_STORAGE_MAINTENANCE_TIME_ZONE` | `America/Sao_Paulo` | Fuso em que o cron é lido. |

Exemplos no `.env`:

```properties
# padrão: disco local, 10 MB
PRUMO_STORAGE_DRIVER=local
PRUMO_STORAGE_ROOT=./data/evidencias
PRUMO_STORAGE_MAX_FILE_SIZE=10MB

# aceitar prints maiores
PRUMO_STORAGE_MAX_FILE_SIZE=25MB
```

Rodando com `./mvnw spring-boot:run`, os arquivos vão para `data/evidencias/` na raiz do projeto. Essa pasta está no `.gitignore`.

Os arquivos são organizados por ano e mês (`2026/11/<uuid>.png`). O nome é gerado pelo servidor; o nome original do arquivo enviado nunca é usado.

> O front (Next.js) também limita o corpo das requisições que passam por ele. O padrão é `11mb`, que cobre o limite de 10 MB do backend. Se aumentar `PRUMO_STORAGE_MAX_FILE_SIZE`, aumente junto `MAX_UPLOAD_BODY_SIZE` no `frontend/.env.local` (por exemplo `26mb` para 25 MB).

> Se você puser um proxy reverso na frente do backend, ajuste o limite de corpo dele para pelo menos o tamanho máximo + 1 MB. No nginx: `client_max_body_size 11m;` para o padrão de 10 MB. Sem isso, o proxy recusa o envio antes de ele chegar ao Prumo, com um 413 que não vem da API.

## Docker

A imagem do backend (o `Dockerfile` na raiz) **nunca** guarda evidências dentro dela. A pasta `/data/evidencias` é declarada como `VOLUME`, e o container roda com um usuário sem privilégios (`prumo`, UID 10001) que é dono dessa pasta.

Para subir o banco e o backend juntos:

```shell
cp .env.example .env    # se ainda não tiver; preencha o que o README pede
docker compose --profile app up -d --build
```

O `docker compose up -d` sem `--profile app` continua subindo só o banco, como antes. O backend lê o mesmo `.env` e as chaves JWT de `./keys` (veja *Chaves JWT* no README). Por padrão ele responde em `http://localhost:8080`.

### Volume nomeado ou bind mount

O `docker-compose.yml` usa um **volume nomeado** (`prumo-evidencias`):

```yaml
volumes:
  - prumo-evidencias:/data/evidencias
```

- **Volume nomeado:** o Docker guarda os dados numa área dele. Um volume novo herda o dono da pasta da imagem, então funciona sem nenhum ajuste de permissão. É o recomendado.
- **Bind mount:** você aponta uma pasta da sua máquina (`./data/evidencias:/data/evidencias`). Fica mais fácil de ver e copiar os arquivos, mas a pasta passa a ter o dono que ela tem no host. A linha já está no `docker-compose.yml`, comentada.

### Erro de permissão (`AccessDeniedException` ou "is not writable")

Na subida, o app confere se consegue gravar na pasta e para com uma mensagem como:

```
The evidence folder /data/evidencias is not writable by the app user (see docs/evidencias.md)
```

Isso quase sempre acontece com bind mount: a pasta do host pertence a outro usuário. Dê a pasta ao UID do container:

```shell
mkdir -p data/evidencias
sudo chown -R 10001:10001 data/evidencias
```

Com volume nomeado, isso só acontece se o volume foi criado antes por outra imagem ou à mão. Corrija o dono dentro dele:

```shell
docker run --rm -v prumo_prumo-evidencias:/data alpine chown -R 10001:10001 /data
```

O nome real do volume é `<projeto>_prumo-evidencias`; o projeto padrão é o nome da pasta (`prumo`). Confira com `docker volume ls`.

Se o backend não subir por não ler `keys/private.pem`, o motivo é o mesmo: o arquivo precisa ser legível pelo UID 10001 (em Linux, `chmod 644 keys/*.pem` numa máquina só sua, ou `chown 10001` nos arquivos).

## Backup e restauração

Esta seção trata do driver `local`. Para o `s3`, veja o [backup no S3](storage-de-evidencias.md#backup-no-s3).

O banco guarda **quais** evidências existem (e a chave de cada arquivo). O volume guarda **os arquivos**. Os dois precisam ser salvos **juntos**, no mesmo momento:

- um banco mais novo que os arquivos aponta para imagens que não existem (o download dá 404);
- arquivos mais novos que o banco viram arquivos órfãos, que ninguém vê. A [limpeza diária](#limpeza-de-arquivos-órfãos) os apaga.

> **Atenção:** `docker compose down -v` apaga os volumes, ou seja, **o banco e todas as evidências**. Para parar sem perder nada, use `docker compose down` (sem `-v`) ou `docker compose stop`.

### Fazer backup

Pare o backend para que nada seja enviado durante a cópia, salve o banco e o volume, e suba de novo:

```shell
mkdir -p backup
docker compose stop prumo-backend
docker compose exec -T prumo-database pg_dump -U app -Fc prumo_db > backup/prumo-db.dump
docker run --rm -v prumo_prumo-evidencias:/data:ro -v "$PWD/backup":/backup alpine \
  tar czf /backup/evidencias.tgz -C /data .
docker compose start prumo-backend
```

Troque `app` e `prumo_db` se você mudou `POSTGRES_USER` e `POSTGRES_DB`. Com bind mount, basta copiar a pasta `data/evidencias`.

### Restaurar

```shell
docker compose stop prumo-backend
docker compose exec -T prumo-database pg_restore -U app -d prumo_db --clean --if-exists < backup/prumo-db.dump
docker run --rm -v prumo_prumo-evidencias:/data -v "$PWD/backup":/backup alpine \
  sh -c 'rm -rf /data/* && tar xzf /backup/evidencias.tgz -C /data && chown -R 10001:10001 /data'
docker compose start prumo-backend
```

Restaure sempre o par (banco e arquivos) do mesmo backup, com o backend parado, como acima. Se você restaurar só o banco, a [limpeza diária](#limpeza-de-arquivos-órfãos) apaga os arquivos que o banco restaurado não conhece. Isso é o esperado, mas é bom saber antes.

## Manutenção noturna

Todo dia às **3h30** (horário de Brasília), o backend roda duas tarefas, nesta ordem:

1. [**Conversão das evidências antigas**](#conversão-das-evidências-antigas) para WebP.
2. [**Limpeza de arquivos órfãos**](#limpeza-de-arquivos-órfãos).

O resultado de cada uma vai para o log. Cada tarefa pode ser desligada sozinha, e o horário muda com `PRUMO_STORAGE_MAINTENANCE_CRON` (veja a [configuração](#configuração)).

### Conversão das evidências antigas

As evidências guardadas antes da [conversão para WebP](#conversão-para-webp) existir ainda estão como PNG ou JPEG. A manutenção as converte, de 50 em 50, com as mesmas regras do envio:

1. lê o arquivo e tenta convertê-lo;
2. se o WebP ficar menor, grava o WebP, aponta o registro para ele e só então apaga o original;
3. se não ficar menor (ou não puder ser convertido), mantém o arquivo como está.

Nos dois casos a evidência fica marcada (coluna `optimized`), então ela não é olhada de novo nas próximas noites. Uma evidência que falha (um erro de leitura, por exemplo) não é marcada e é tentada de novo na noite seguinte.

Se alguém remover a evidência enquanto ela é convertida, o registro não volta e o WebP novo é descartado. O registro só é trocado se ainda apontar para o arquivo original. Se o processo cair entre gravar o WebP e apagar o original, sobra no máximo um arquivo órfão, que a limpeza recolhe.

Exemplo de log: `Evidence conversion: 120 checked, 97 converted to WebP, 18350 KB saved, 0 failed and will be tried again`. Quando não há nada a converter, nada é registrado.

Evidências enviadas com a conversão desligada (`PRUMO_STORAGE_WEBP_ENABLED=false`) não são convertidas depois, porque já são marcadas no envio.

### Limpeza de arquivos órfãos

Um arquivo órfão é um arquivo guardado que nenhuma evidência do banco aponta. Excluir uma evidência, uma história ou um workspace já apaga os arquivos na hora. Mesmo assim, órfãos podem sobrar:

- quando a remoção do arquivo falha depois que o registro já saiu do banco;
- quando o processo cai no meio de um envio e sobra um temporário (`.upload-*.tmp`);
- quando um banco mais antigo é restaurado sem os arquivos correspondentes.

Depois da conversão, a manutenção:

1. lista os arquivos guardados há mais de **1 dia** (a carência);
2. confere, em lotes de 500, quais deles têm uma evidência no banco;
3. apaga os que não têm.

Regras de segurança:

- **A carência existe porque o envio grava o arquivo antes de salvar o registro.** Um arquivo recém-chegado ainda não tem registro, e a limpeza não pode apagá-lo.
- **Se o banco não tiver nenhuma evidência, a limpeza não apaga nada.** É mais provável que o app esteja apontando para um banco errado ou vazio do que todos os arquivos serem órfãos. O log registra um aviso.
- Um arquivo que não puder ser apagado não interrompe a rotina: ele é contado no log e a próxima execução tenta de novo.

Exemplo de log: `Evidence orphan cleanup: 1240 files checked, 3 orphans removed`. Para desligar só a limpeza, use `PRUMO_STORAGE_CLEANUP_ENABLED=false`.

## Limitações do driver de disco

O driver `local` grava num disco da máquina em que o backend roda. Ele **não serve** para:

- **ambientes serverless ou de disco efêmero** (o disco some a cada deploy ou reinício);
- **várias réplicas do backend** sem um volume compartilhado entre elas (cada réplica veria só os arquivos que ela mesma gravou).

Nesses casos, [guarde as evidências num bucket S3](#guardar-num-bucket-s3).

Outros pontos:

- Se o processo cair no meio de um envio, pode sobrar um arquivo temporário oculto (`.upload-*.tmp`) na pasta. Ele nunca é servido, e a [limpeza diária](#limpeza-de-arquivos-órfãos) o apaga.
- A limpeza percorre a pasta inteira. Com centenas de milhares de arquivos, ela leva mais tempo, mas roda de madrugada e não bloqueia o app.

## Guardar num bucket S3

O driver `s3` guarda as evidências em qualquer bucket compatível com o S3: AWS S3, Cloudflare R2, Backblaze B2, MinIO ou RustFS. Ele serve para várias réplicas do backend, para disco efêmero e para não ter um volume para cuidar. O download vira um redirecionamento para uma URL assinada, e o navegador baixa a imagem direto do bucket.

Em resumo:

1. crie um bucket privado e uma credencial só para ele;
2. no `.env`, troque para `PRUMO_STORAGE_DRIVER=s3` e preencha as variáveis `PRUMO_STORAGE_S3_*` do seu provedor;
3. reinicie o backend. Ele confere o bucket ao subir e não sobe se algo estiver errado.

Para experimentar sem conta em nuvem, `docker compose --profile s3 up -d` sobe um bucket local (RustFS) já criado. O passo a passo de cada provedor, a migração das evidências que já estão no disco, o backup e os cuidados de segurança estão em [storage-de-evidencias.md](storage-de-evidencias.md#driver-s3-passo-a-passo).

A conversão para WebP, a manutenção noturna e as regras de acesso funcionam igual nos dois drivers. A limpeza de órfãos só olha os objetos debaixo do prefixo configurado que têm formato de chave de evidência; o resto do bucket nunca é tocado.

## Segurança

O que é validado no envio:

- **Autenticação e permissão:** só membros do workspace enviam, e a história precisa existir nele.
- **Tamanho:** o limite vale duas vezes, no servidor HTTP (multipart) e na leitura do arquivo, que é interrompida assim que passa do limite. Nada incompleto fica gravado.
- **Tipo real:** os primeiros bytes (os *magic numbers*) são conferidos com o [Apache Tika](https://tika.apache.org/). O nome do arquivo e o `Content-Type` do cliente são ignorados. Só PNG, JPEG e WebP passam.
- **Nome do arquivo:** gerado pelo servidor (`ano/mês/uuid.extensão`). O que o cliente mandou nunca vira caminho, então não há como escrever fora da pasta.
- **Integridade:** o SHA-256 do arquivo guardado (depois da [conversão](#conversão-para-webp)) é calculado no envio e guardado no banco.
- **Decodificação:** só PNG e JPEG são decodificados, para a conversão. O tamanho em pixels é lido do cabeçalho antes, e imagens acima do limite nunca são decodificadas. Uma imagem malformada não derruba o envio: ela é guardada como chegou.
- **Escrita atômica:** o arquivo vai para um temporário e só depois é movido para o lugar. Um envio interrompido não deixa meio arquivo.

Por que o download passa por um endpoint autenticado:

- A pasta de evidências **não** é exposta como conteúdo estático. Ninguém baixa um arquivo só por adivinhar o endereço.
- Cada download passa pela mesma regra de acesso da história: quem não é membro do workspace recebe 404.
- As respostas levam `Cache-Control: private` (só o navegador de quem baixou guarda a cópia, nunca um cache compartilhado) e `X-Content-Type-Options: nosniff` (o navegador não tenta adivinhar outro tipo para o arquivo).
- Com o driver `s3`, a resposta é um redirecionamento 302 (sem cache) para uma URL assinada que vence em 5 minutos, depois da mesma checagem de acesso. O bucket continua privado. Os cuidados próprios do S3 estão em [storage-de-evidencias.md](storage-de-evidencias.md#segurança-no-s3).

## O que ainda não existe

Pontos conhecidos que ficaram de fora, com o caminho sugerido para cada um:

- **Miniaturas próprias.** A galeria mostra a imagem inteira reduzida pelo navegador. A conversão para WebP deixa os arquivos pequenos, mas uma história com muitos prints grandes baixa tudo. Gerar uma miniatura no envio (uma segunda chave no storage) resolveria.
- **Várias réplicas do backend.** A v1 roda com [uma réplica só](../README.md#uma-réplica-só). A [manutenção noturna](#manutenção-noturna) roda em todas as réplicas ao mesmo tempo, sem trava entre elas. Não há risco de perder ou corromper dados (a troca de arquivo é um `UPDATE` condicional e apagar é idempotente), mas o trabalho se repete e o log pode registrar falhas que se resolvem sozinhas. Com mais de uma réplica, deixe a manutenção ligada em só uma (`PRUMO_STORAGE_WEBP_CONVERT_STORED=false` e `PRUMO_STORAGE_CLEANUP_ENABLED=false` nas outras) ou adicione uma trava distribuída (por exemplo, ShedLock).
- **Perfil de cor.** O WebP gerado não leva o perfil ICC do original. Fotos em Display P3 podem ficar com cores um pouco diferentes; prints de tela não são afetados.
- **Cota por workspace.** Não há limite de espaço total, só de tamanho por arquivo.
- **Migração automática entre drivers.** Trocar `local` por `s3` (ou o contrário) exige copiar os arquivos antes; o passo a passo está em [storage-de-evidencias.md](storage-de-evidencias.md#migrar-do-disco-para-o-s3).
- **Backend no Docker com o bucket local.** O backend enxerga o RustFS por `prumo-rustfs` e o navegador por `localhost`, então o `.env` muda entre rodar pela IDE e pelo Docker ([detalhes](storage-de-evidencias.md#passo-2-configure-o-env)).
