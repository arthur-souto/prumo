# Evidências

Uma **evidência** é uma imagem (um print, por exemplo) anexada a uma história para mostrar que o trabalho foi feito. Ela pode ficar solta na história ou ligada a um dos critérios de aceite.

Este guia é para quem usa e para quem hospeda o Prumo. A arquitetura do armazenamento e o passo a passo para criar um novo driver estão em [storage-de-evidencias.md](storage-de-evidencias.md).

## Sumário

- [Como usar](#como-usar)
- [Limites](#limites)
- [Configuração](#configuração)
- [Docker](#docker)
- [Backup e restauração](#backup-e-restauração)
- [Limitações do driver de disco](#limitações-do-driver-de-disco)
- [Segurança](#segurança)

## Como usar

Na interface, abra a história no quadro ou no backlog. A seção **Evidências** fica logo acima dos comentários:

- **Enviar:** clique em *Adicionar imagens*, arraste arquivos para a área tracejada ou cole um print com Ctrl+V (Cmd+V no Mac). Colar dentro de um campo de texto não envia nada, para não atrapalhar quem está escrevendo. Dá para enviar várias imagens de uma vez.
- **Ver:** as miniaturas abrem a imagem ampliada, com autor, data e tamanho. As setas (na tela ou no teclado) passam para a anterior e a próxima, e *Abrir original* abre a imagem numa aba.
- **Ligar a um critério de aceite:** na imagem ampliada, escolha o critério em *Comprova o critério de aceite*. A miniatura passa a mostrar o texto do critério. *Nenhum* desfaz o vínculo. Só aparecem os critérios já salvos na história.
- **Remover:** na imagem ampliada, o ícone de lixeira aparece para quem enviou e para donos e admins do workspace.

As imagens chegam ao navegador pelo front (`/api/workspaces/{id}/evidences/{evidenceId}/content`), que repassa o token da sessão ao backend. O token nunca fica exposto à página.

Pela API (todas as rotas exigem o token de acesso):

| Ação | Rota |
|---|---|
| Enviar uma imagem | `POST /api/v1/workspaces/{id}/stories/{key}/evidences` (`multipart/form-data`, campo `file`) |
| Listar as evidências da história | `GET /api/v1/workspaces/{id}/stories/{key}/evidences` |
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

As imagens são guardadas como chegaram, sem compressão nem conversão.

## Configuração

Todas as propriedades ficam em `app.storage` (`application.yaml`) e podem ser trocadas por variável de ambiente.

| Propriedade | Variável de ambiente | Padrão | Para que serve |
|---|---|---|---|
| `app.storage.driver` | `PRUMO_STORAGE_DRIVER` | `local` | Qual storage usar. `local` (disco) é o único que vem com o Prumo. |
| `app.storage.root` | `PRUMO_STORAGE_ROOT` | `./data/evidencias` (no Docker: `/data/evidencias`) | Pasta do driver `local`. Um caminho relativo parte da pasta em que o app roda. |
| `app.storage.max-file-size` | `PRUMO_STORAGE_MAX_FILE_SIZE` | `10MB` | Maior arquivo aceito. Aceita `KB`, `MB` e `GB`. |
| `app.storage.signed-url-ttl` | `PRUMO_STORAGE_SIGNED_URL_TTL` | `5m` | Validade da URL temporária de download, para drivers que a oferecem (S3, por exemplo). O `local` ignora. |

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

O banco guarda **quais** evidências existem (e a chave de cada arquivo). O volume guarda **os arquivos**. Os dois precisam ser salvos **juntos**, no mesmo momento:

- um banco mais novo que os arquivos aponta para imagens que não existem (o download dá 404);
- arquivos mais novos que o banco viram arquivos órfãos, que ninguém vê e ocupam espaço.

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

Restaure sempre o par (banco e arquivos) do mesmo backup.

## Limitações do driver de disco

O driver `local` grava num disco da máquina em que o backend roda. Ele **não serve** para:

- **ambientes serverless ou de disco efêmero** (o disco some a cada deploy ou reinício);
- **várias réplicas do backend** sem um volume compartilhado entre elas (cada réplica veria só os arquivos que ela mesma gravou).

Nesses casos, use um driver de armazenamento de objetos (S3 compatível, como Cloudflare R2, Backblaze B2 ou MinIO). O Prumo ainda não traz um, mas foi feito para recebê-lo sem mexer no resto do código: veja [storage-de-evidencias.md](storage-de-evidencias.md).

Outros pontos:

- Se o processo cair no meio de um envio, pode sobrar um arquivo temporário oculto (`.upload-*.tmp`) na pasta. Ele nunca é servido e pode ser apagado.
- Excluir um **workspace** apaga os registros das evidências (em cascata no banco), mas os arquivos ficam no disco. Uma rotina de limpeza de órfãos está nos próximos passos.

## Segurança

O que é validado no envio:

- **Autenticação e permissão:** só membros do workspace enviam, e a história precisa existir nele.
- **Tamanho:** o limite vale duas vezes, no servidor HTTP (multipart) e na leitura do arquivo, que é interrompida assim que passa do limite. Nada incompleto fica gravado.
- **Tipo real:** os primeiros bytes (os *magic numbers*) são conferidos com o [Apache Tika](https://tika.apache.org/). O nome do arquivo e o `Content-Type` do cliente são ignorados. Só PNG, JPEG e WebP passam.
- **Nome do arquivo:** gerado pelo servidor (`ano/mês/uuid.extensão`). O que o cliente mandou nunca vira caminho, então não há como escrever fora da pasta.
- **Integridade:** o SHA-256 do arquivo é calculado durante a gravação e guardado no banco.
- **Escrita atômica:** o arquivo vai para um temporário e só depois é movido para o lugar. Um envio interrompido não deixa meio arquivo.

Por que o download passa por um endpoint autenticado:

- A pasta de evidências **não** é exposta como conteúdo estático. Ninguém baixa um arquivo só por adivinhar o endereço.
- Cada download passa pela mesma regra de acesso da história: quem não é membro do workspace recebe 404.
- As respostas levam `Cache-Control: private` (só o navegador de quem baixou guarda a cópia, nunca um cache compartilhado) e `X-Content-Type-Options: nosniff` (o navegador não tenta adivinhar outro tipo para o arquivo).
- Drivers que oferecem URL temporária assinada (S3, por exemplo) respondem com um redirecionamento 302 para ela, depois da mesma checagem de acesso.
