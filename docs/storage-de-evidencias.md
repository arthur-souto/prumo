# Storage de evidências

Como o Prumo guarda os arquivos das [evidências](evidencias.md), como usar um bucket S3 no lugar do disco e como adicionar um novo lugar para guardá-los.

O Prumo é auto-hospedado e não pode depender de um serviço pago. Por isso o armazenamento é **plugável**, e vem com dois *drivers*:

- **`local`** (padrão): disco da máquina, um volume no Docker;
- **`s3`**: qualquer bucket compatível com a API do S3, como AWS S3, Cloudflare R2, Backblaze B2, MinIO ou RustFS.

Trocar de driver não muda o domínio, os casos de uso nem os controllers.

## Sumário

- [Arquitetura](#arquitetura)
- [O contrato da porta](#o-contrato-da-porta)
- [Driver S3, passo a passo](#driver-s3-passo-a-passo)
- [Migrar do disco para o S3](#migrar-do-disco-para-o-s3)
- [Como adicionar um novo storage](#como-adicionar-um-novo-storage)
- [Teste de contrato](#teste-de-contrato)

## Arquitetura

O domínio e os casos de uso conhecem só a porta `EvidenceStoragePort`. Cada driver é um adapter que implementa essa porta. A configuração escolhe qual adapter vira o bean, pela propriedade `app.storage.driver`.

```mermaid
flowchart LR
    subgraph Web["adapter.in.web"]
        C[EvidenceController]
    end
    subgraph App["application"]
        U[UploadEvidenceService<br/>GetEvidenceContentService<br/>DeleteEvidenceService]
        P{{EvidenceStoragePort}}
        D{{MediaTypeDetectorPort}}
        O{{ImageOptimizerPort}}
        R{{EvidenceRepositoryPort}}
    end
    subgraph Domain["domain"]
        E[Evidence<br/>storageKey relativa]
    end
    subgraph Out["adapter.out"]
        L[LocalDiskEvidenceStorage<br/>driver = local]
        S[S3EvidenceStorage<br/>driver = s3]
        T[TikaMediaTypeDetector]
        W[WebpImageOptimizer]
        J[EvidencePersistenceAdapter]
    end
    C --> U
    U --> E
    U --> P
    U --> D
    U --> O
    U --> R
    L -.implementa.-> P
    S -.implementa.-> P
    T -.implementa.-> D
    W -.implementa.-> O
    J -.implementa.-> R
    L --> V[(volume<br/>/data/evidencias)]
    S --> B[(bucket S3<br/>prefixo/ano/mês/arquivo)]
    J --> DB[(PostgreSQL)]
```

O banco guarda só a **chave relativa** (`storage_key`, por exemplo `2026/11/<uuid>.webp`). A chave é opaca: cada driver decide como ela vira um caminho em disco ou um objeto num bucket. Por isso o banco nunca tem URL nem caminho absoluto, e trocar de driver é uma questão de copiar os arquivos mantendo as chaves (veja [Migrar do disco para o S3](#migrar-do-disco-para-o-s3)).

As regras de arquitetura do projeto (ArchUnit) garantem que `domain` e `application` não importam nada de `infrastructure`. O SDK da AWS só aparece em `infrastructure`.

### Fluxo de envio

```mermaid
sequenceDiagram
    actor U as Usuário
    participant C as EvidenceController
    participant S as UploadEvidenceService
    participant D as MediaTypeDetectorPort
    participant O as ImageOptimizerPort
    participant P as EvidenceStoragePort
    participant R as EvidenceRepositoryPort
    U->>C: POST .../stories/{key}/evidences (multipart)
    C->>S: execute(comando com o stream)
    S->>S: confere que o usuário é membro e a história existe
    S->>D: detect(primeiros bytes)
    D-->>S: image/png
    S->>S: lê o arquivo, parando se passar do limite
    S->>O: optimize(bytes, image/png)
    O-->>S: WebP sem perdas (ou vazio: fica o original)
    S->>S: fica com o menor, calcula o SHA-256,<br/>gera a chave ano/mês/uuid.webp
    S->>P: put(chave, bytes)
    P-->>S: gravado (no disco, temporário + move atômico<br/>no S3, um PutObject)
    S->>R: save(Evidence)
    alt falha ao salvar no banco
        S->>P: delete(chave)
    end
    S-->>C: evidência
    C-->>U: 201
```

Se o arquivo passa do limite no meio da leitura, a leitura para com a exceção, nada chega ao storage e a resposta é 413. O arquivo fica em memória (no máximo o limite) para poder ser convertido; as regras da conversão estão em [evidencias.md](evidencias.md#conversão-para-webp). A conversão fica numa porta própria, separada do storage, então vale para qualquer driver.

### Fluxo de download

```mermaid
sequenceDiagram
    actor U as Navegador
    participant F as Front (BFF)
    participant C as EvidenceController
    participant S as GetEvidenceContentService
    participant P as EvidenceStoragePort
    participant B as Bucket S3
    U->>F: GET /api/.../evidences/{id}/content (img src)
    F->>C: mesma rota, com o token
    C->>S: execute
    S->>S: confere que o usuário é membro do workspace da evidência
    S->>P: signedUrl(chave, ttl)
    alt driver s3 (URL assinada ligada)
        P-->>S: URL assinada, válida por 5 min
        C-->>F: 302 Location: URL
        F-->>U: 302 Location: URL
        U->>B: GET URL assinada
        B-->>U: 200 image/webp
    else disco local, ou s3 com URL assinada desligada
        S->>P: get(chave)
        P-->>S: stream + tamanho
        C-->>F: 200 com Content-Type, Content-Length,<br/>Cache-Control: private e nosniff
        F-->>U: 200
    end
```

Com URL assinada, o arquivo não passa pelo backend nem pelo front: o navegador baixa direto do bucket. A checagem de acesso acontece antes, e a URL vence em poucos minutos.

## O contrato da porta

`EvidenceStoragePort` (em `application.port.out`):

| Método | Contrato |
|---|---|
| `put(key, InputStream, contentType)` | Grava o stream inteiro sob a chave. A escrita é atômica: se falhar, inclusive por uma exceção lançada pelo próprio stream, nada fica sob a chave. Quem chama fecha o stream. |
| `get(key)` | Abre o arquivo e devolve `StoredFile(stream, tamanho)`. Quem recebe fecha o stream. Lança `ResourceNotFoundException` (exceção de domínio) se não existir. |
| `delete(key)` | Remove. Remover uma chave vazia não é erro. |
| `keysStoredBefore(cutoff)` | Lista as chaves gravadas antes do instante, incluindo sobras de gravações interrompidas. Cada chave listada pode ser passada para `delete`. Quem recebe fecha o `Stream`. A [limpeza de órfãos](evidencias.md#limpeza-de-arquivos-órfãos) usa esse método. A [conversão das evidências antigas](evidencias.md#conversão-das-evidências-antigas) usa só `get`, `put` e `delete`. |
| `signedUrl(key, ttl)` | Opcional, padrão `Optional.empty()`. Drivers com URL temporária (S3) devolvem a URL; a API então redireciona em vez de fazer o stream. |

Todo driver deve recusar uma chave que escaparia da sua área (`../`, caminho absoluto) com `IllegalArgumentException`. As chaves são geradas pelo servidor, então uma chave inválida é um erro de programação, não uma entrada do usuário.

## Driver S3, passo a passo

O driver `s3` (`S3EvidenceStorage`) usa o SDK oficial da AWS para Java (v2) e funciona com qualquer serviço compatível com o S3.

### Como ele guarda

- Cada chave vira o objeto `<prefixo>/<chave>`, por exemplo `evidencias/2026/11/<uuid>.webp`. O prefixo é opcional e permite dividir o bucket com outros dados.
- O objeto leva `Content-Type` (o tipo real, conferido no envio), `Cache-Control: private, max-age=3600` e `Content-Disposition: inline`.
- O envio é um único `PutObject`, que é atômico: o objeto aparece inteiro ou não aparece. O arquivo já está em memória (por causa da conversão), então um envio que falha no meio não manda nada.
- O download é um redirecionamento para uma URL assinada (presigned GET) válida por `PRUMO_STORAGE_SIGNED_URL_TTL` (5 minutos por padrão). Se o navegador não alcança o bucket, desligue com `PRUMO_STORAGE_S3_SIGNED_URLS=false` e a API passa a repassar o arquivo.
- A [limpeza de órfãos](evidencias.md#limpeza-de-arquivos-órfãos) lista só os objetos debaixo do prefixo **e** com formato de chave de evidência (`ano/mês/arquivo`). Outros objetos no bucket, mesmo dentro do prefixo, nunca são apagados.
- Ao subir, o app faz um `HeadBucket`. Se o endpoint, as credenciais ou o bucket estiverem errados, ele **não sobe**, com a mensagem `Cannot reach the evidence bucket '...'`. É melhor falhar no deploy do que no primeiro envio.

### Configuração

| Propriedade | Variável de ambiente | Padrão | Para que serve |
|---|---|---|---|
| `app.storage.driver` | `PRUMO_STORAGE_DRIVER` | `local` | `s3` liga este driver. |
| `app.storage.s3.bucket` | `PRUMO_STORAGE_S3_BUCKET` | (obrigatório) | Nome do bucket. Ele precisa existir; o Prumo não cria buckets. |
| `app.storage.s3.endpoint` | `PRUMO_STORAGE_S3_ENDPOINT` | vazio (AWS) | Endereço da API S3. Vazio usa a AWS da região abaixo. Para R2, B2, MinIO e RustFS, é obrigatório. |
| `app.storage.s3.region` | `PRUMO_STORAGE_S3_REGION` | `us-east-1` | Região. Entra na assinatura das requisições; R2 usa `auto`. |
| `app.storage.s3.prefix` | `PRUMO_STORAGE_S3_PREFIX` | vazio | Pasta dentro do bucket, por exemplo `evidencias`. Barras no começo e no fim são ignoradas. |
| `app.storage.s3.access-key-id` | `PRUMO_STORAGE_S3_ACCESS_KEY_ID` | vazio | Chave de acesso. Vazio usa a cadeia padrão da AWS (variáveis `AWS_*`, perfil, papel IAM da máquina). |
| `app.storage.s3.secret-access-key` | `PRUMO_STORAGE_S3_SECRET_ACCESS_KEY` | vazio | Segredo da chave acima. |
| `app.storage.s3.path-style` | `PRUMO_STORAGE_S3_PATH_STYLE` | `false` | `true` usa `endpoint/bucket/objeto` em vez de `bucket.endpoint/objeto`. Ligue para MinIO e RustFS. |
| `app.storage.s3.public-endpoint` | `PRUMO_STORAGE_S3_PUBLIC_ENDPOINT` | igual ao `endpoint` | Endereço do bucket **visto pelo navegador**, usado só nas URLs assinadas. Útil quando o backend fala com o bucket por um nome interno (Docker). |
| `app.storage.s3.signed-urls` | `PRUMO_STORAGE_S3_SIGNED_URLS` | `true` | `true` redireciona o download para o bucket; `false` faz a API repassar o arquivo. |
| `app.storage.signed-url-ttl` | `PRUMO_STORAGE_SIGNED_URL_TTL` | `5m` | Validade de cada URL assinada. |

As credenciais vêm só do ambiente (`.env`, variáveis do serviço ou papel IAM). Nunca as coloque em arquivos versionados.

### Passo 1: crie o bucket e uma credencial

Em qualquer provedor:

1. crie um bucket **privado** (sem acesso público e sem site estático);
2. crie uma credencial que só enxergue esse bucket, com permissão de listar, ler, gravar e apagar objetos;
3. anote o endpoint, a região, o nome do bucket, a chave e o segredo.

Na AWS, a política mínima da credencial (troque `meu-bucket` e `evidencias`):

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "s3:ListBucket",
      "Resource": "arn:aws:s3:::meu-bucket"
    },
    {
      "Effect": "Allow",
      "Action": ["s3:GetObject", "s3:PutObject", "s3:DeleteObject"],
      "Resource": "arn:aws:s3:::meu-bucket/evidencias/*"
    }
  ]
}
```

`s3:ListBucket` também é o que autoriza o `HeadBucket` da subida.

### Passo 2: configure o `.env`

Escolha o bloco do seu provedor. Todos os valores entre `<>` são seus.

**RustFS local (desenvolvimento)**. O `docker-compose.yml` tem um bucket S3 local no perfil `s3`:

```shell
docker compose --profile s3 up -d
```

Isso sobe o RustFS em `127.0.0.1:9000` (API) e `127.0.0.1:9001` (console em `http://localhost:9001/rustfs/console/index.html`) e cria o bucket `prumo-evidencias`. O login padrão é `prumo-dev` / `prumo-dev-secret`, que você troca com `RUSTFS_ACCESS_KEY` e `RUSTFS_SECRET_KEY` no `.env`. Os objetos ficam no volume `prumo-rustfs-data`.

```properties
PRUMO_STORAGE_DRIVER=s3
PRUMO_STORAGE_S3_ENDPOINT=http://localhost:9000
PRUMO_STORAGE_S3_BUCKET=prumo-evidencias
PRUMO_STORAGE_S3_PREFIX=evidencias
PRUMO_STORAGE_S3_ACCESS_KEY_ID=prumo-dev
PRUMO_STORAGE_S3_SECRET_ACCESS_KEY=prumo-dev-secret
PRUMO_STORAGE_S3_PATH_STYLE=true
```

Se o backend também roda no Docker (`--profile app`), ele enxerga o bucket por `prumo-rustfs`, mas o navegador não. Nesse caso, use:

```properties
PRUMO_STORAGE_S3_ENDPOINT=http://prumo-rustfs:9000
PRUMO_STORAGE_S3_PUBLIC_ENDPOINT=http://localhost:9000
```

e suba os dois perfis juntos: `docker compose --profile app --profile s3 up -d --build`. O backend espera o bucket ser criado antes de subir.

**AWS S3**:

```properties
PRUMO_STORAGE_DRIVER=s3
PRUMO_STORAGE_S3_REGION=<sa-east-1>
PRUMO_STORAGE_S3_BUCKET=<meu-bucket>
PRUMO_STORAGE_S3_PREFIX=evidencias
PRUMO_STORAGE_S3_ACCESS_KEY_ID=<AKIA...>
PRUMO_STORAGE_S3_SECRET_ACCESS_KEY=<segredo>
```

Sem `ENDPOINT`. Numa máquina com papel IAM (EC2, ECS), deixe as duas chaves vazias.

**Cloudflare R2**. A conta e as chaves ficam em *R2 > Manage R2 API Tokens*, com a permissão *Object Read & Write* restrita ao bucket:

```properties
PRUMO_STORAGE_DRIVER=s3
PRUMO_STORAGE_S3_ENDPOINT=https://<account-id>.r2.cloudflarestorage.com
PRUMO_STORAGE_S3_REGION=auto
PRUMO_STORAGE_S3_BUCKET=<meu-bucket>
PRUMO_STORAGE_S3_PREFIX=evidencias
PRUMO_STORAGE_S3_ACCESS_KEY_ID=<access key id>
PRUMO_STORAGE_S3_SECRET_ACCESS_KEY=<secret access key>
```

**Backblaze B2**. O endpoint aparece na página do bucket, e a região é o trecho do meio dele. Crie uma *Application Key* restrita ao bucket:

```properties
PRUMO_STORAGE_DRIVER=s3
PRUMO_STORAGE_S3_ENDPOINT=https://s3.<us-west-004>.backblazeb2.com
PRUMO_STORAGE_S3_REGION=<us-west-004>
PRUMO_STORAGE_S3_BUCKET=<meu-bucket>
PRUMO_STORAGE_S3_PREFIX=evidencias
PRUMO_STORAGE_S3_ACCESS_KEY_ID=<keyID>
PRUMO_STORAGE_S3_SECRET_ACCESS_KEY=<applicationKey>
```

**MinIO ou outro S3 auto-hospedado**: como o RustFS local, com `PATH_STYLE=true` e o endereço do seu servidor. Ele precisa ser alcançável pelo navegador no `PUBLIC_ENDPOINT` (ou no `ENDPOINT`), ou desligue as URLs assinadas.

> O SDK é configurado para só mandar checksums quando a operação exige. Os SDKs recentes da AWS mandam por padrão um tipo de checksum que nem todo serviço compatível aceita (o B2 e versões antigas do MinIO recusam). Isso não muda nada na AWS.

### Passo 3: reinicie e confira

1. Reinicie o backend. Se ele não subir com `Cannot reach the evidence bucket`, confira endpoint, região, chaves, `PATH_STYLE` e o nome do bucket.
2. Anexe uma imagem a uma história. Ela deve aparecer no bucket como `<prefixo>/<ano>/<mês>/<uuid>.webp` (no RustFS local, pelo console).
3. Abra a imagem no Prumo. Na aba *Rede* do navegador, o `GET .../content` responde `302`, e a imagem vem do endereço do bucket.

Se a miniatura aparece quebrada mas o envio funcionou, o navegador não alcança o endereço da URL assinada. Ajuste `PRUMO_STORAGE_S3_PUBLIC_ENDPOINT` ou desligue com `PRUMO_STORAGE_S3_SIGNED_URLS=false`.

### Segurança no S3

- **Bucket privado.** As evidências só são lidas por URL assinada, que é gerada depois da checagem de acesso e vence em minutos. Não libere leitura pública.
- **Credencial restrita** ao bucket (e, se possível, ao prefixo), como na política acima. O Prumo não precisa de nenhuma permissão de administração.
- **Bucket só do Prumo, ou prefixo próprio.** A limpeza só toca no que está debaixo do prefixo e tem formato de chave de evidência, mas um bucket dedicado é mais simples de proteger e de fazer backup.
- **Sem CORS.** O front mostra as imagens com `<img src>`, que segue o redirecionamento sem precisar de CORS no bucket.
- **Diferença do download direto:** o bucket não manda `X-Content-Type-Options: nosniff`. O risco é baixo, porque o `Content-Type` gravado é o tipo real conferido no envio e só imagens são aceitas. Se quiser o cabeçalho, desligue as URLs assinadas, e a API passa a servir o arquivo com ele.
- **Quem tem a URL assinada baixa o arquivo enquanto ela vale.** Por isso a validade padrão é curta (5 minutos) e a resposta de redirecionamento não é guardada em cache.

### Backup no S3

O banco e o bucket precisam ser salvos **juntos**, como no disco (veja [evidencias.md](evidencias.md#backup-e-restauração)). As opções, da mais simples à mais robusta:

- **versionamento do bucket**, que guarda as versões antigas e apagadas de cada objeto (combine com uma regra de ciclo de vida que apague versões antigas depois de alguns dias);
- **cópia periódica** para outro bucket ou para o disco com `rc mirror`, `aws s3 sync` ou `rclone sync`, no mesmo momento do `pg_dump`.

## Migrar do disco para o S3

As chaves são as mesmas nos dois drivers, então migrar é copiar a pasta para o bucket **mantendo os caminhos** debaixo do prefixo. O banco não muda.

1. Crie o bucket e a credencial ([passo 1](#passo-1-crie-o-bucket-e-uma-credencial)).
2. Pare o backend, para que nenhum envio fique de fora da cópia.
3. Copie a pasta das evidências para `<bucket>/<prefixo>/`. Com o `rc` que vem na imagem do RustFS (serve para qualquer provedor S3), a partir do volume Docker:

   ```shell
   docker run --rm -v prumo_prumo-evidencias:/data:ro --entrypoint sh rustfs/rustfs:1.0.6 -c '
     rc alias set destino <endpoint> <access-key> <secret-key> &&
     rc mirror /data destino/<bucket>/<prefixo>'
   ```

   Com bind mount ou rodando fora do Docker, troque `prumo_prumo-evidencias` pela pasta (`-v "$PWD/data/evidencias":/data:ro`). Para o RustFS local do compose, o endpoint é `http://prumo-rustfs:9000`; acrescente `--network prumo_default` ao `docker run`. O `rc` grava o `Content-Type` certo pela extensão (`image/png`, `image/jpeg`, `image/webp`).

   Se sobrar algum `.upload-*.tmp` (de um envio interrompido), ele é copiado junto, mas nunca é servido nem apagado pela limpeza, porque não tem formato de chave. Pode apagá-lo do bucket à mão.
4. Configure o `.env` com o driver `s3` ([passo 2](#passo-2-configure-o-env)) e suba o backend.
5. Abra algumas evidências antigas no Prumo para conferir. Guarde a pasta antiga até ter certeza; depois, apague-a.

Para voltar do S3 para o disco, é o mesmo caminho ao contrário: `rc mirror destino/<bucket>/<prefixo> /data` com o volume montado sem `:ro`, e `chown -R 10001:10001` na pasta, como na [restauração](evidencias.md#restaurar).

## Como adicionar um novo storage

O driver S3 (`S3EvidenceStorage`) é o exemplo completo a seguir. Para outro serviço (Azure Blob, Google Cloud Storage, WebDAV), os passos são os mesmos.

### 1. Implemente a porta

Crie a classe em `infrastructure/adapter/out/storage`:

```java
public class AzureBlobEvidenceStorage implements EvidenceStoragePort, AutoCloseable {

    @Override
    public void put(String key, InputStream content, String contentType) { /* upload atômico */ }

    @Override
    public StoredFile get(String key) { /* download; inexistente -> ResourceNotFoundException */ }

    @Override
    public void delete(String key) { /* remove, sem erro se não existir */ }

    @Override
    public Stream<String> keysStoredBefore(Instant cutoff) { /* listagem paginada e preguiçosa */ }

    @Override
    public Optional<URI> signedUrl(String key, Duration ttl) { /* URL temporária, se o serviço tiver */ }
}
```

Cuidados:

- `put` precisa ser atômico. No S3, um `PutObject` já é; no disco, use temporário + `Files.move` com `ATOMIC_MOVE`.
- Se o stream lançar uma exceção no meio (o limite de tamanho faz isso), nada pode ficar gravado.
- `get` de uma chave que não existe lança `ResourceNotFoundException`.
- Recuse chaves que escapem da área do driver.
- `keysStoredBefore` deve ser preguiçoso (paginar a listagem conforme o `Stream` é consumido), porque um bucket pode ter muitos objetos. Se o lugar é compartilhado, liste só o que tem formato de chave de evidência, como o S3 faz.
- Se o driver segura conexões, implemente `AutoCloseable`: o Spring fecha o bean quando o app para.
- Se a configuração pode estar errada (endereço, credenciais), confira no construtor e falhe com uma mensagem clara.

### 2. Registre o bean com `@ConditionalOnProperty`

Em `infrastructure/config/StorageConfig`, como o `s3EvidenceStorage`:

```java
@Bean
@ConditionalOnProperty(prefix = "app.storage", name = "driver", havingValue = "azure")
EvidenceStoragePort azureEvidenceStorage(StorageProperties properties) {
    return new AzureBlobEvidenceStorage(/* cliente a partir de properties.azure() */);
}
```

Só um driver vira bean, de acordo com `app.storage.driver`. O `local` usa `matchIfMissing = true` e continua sendo o padrão.

### 3. Adicione as propriedades

Acrescente um record aninhado em `StorageProperties` (como `StorageProperties.S3`), com padrões no construtor compacto, e as linhas em `application.yaml` com variáveis de ambiente `PRUMO_STORAGE_<DRIVER>_*`. Credenciais vêm só de variáveis de ambiente, nunca de arquivos versionados. Acrescente as variáveis, comentadas, no `.env.example`.

### 4. Teste com o teste de contrato

O teste de contrato abstrato verifica o comportamento que a porta promete. Um novo driver estende esse teste e só diz como criar a instância. Se o driver fala com um serviço externo, suba um emulador com o Testcontainers, como o S3 faz com o RustFS. Veja a seção [Teste de contrato](#teste-de-contrato).

### 5. Documente

- Acrescente as propriedades numa tabela como a do [driver S3](#configuração).
- Diga em que cenários o driver serve e como fazer backup dos arquivos dele.
- Inclua o driver no diagrama acima.

## Teste de contrato

`EvidenceStorageContractTest` (em `src/test/.../infrastructure/adapter/out/storage`) é uma classe abstrata com o que todo driver promete:

| Teste | O que garante |
|---|---|
| `readsBackWhatWasStoredWithItsSize` | `get` devolve os mesmos bytes e o tamanho certo |
| `listsTheKeysStoredBeforeTheCutoffSoTheyCanBeRemoved` | `keysStoredBefore` respeita o instante, e cada chave listada pode ser apagada |
| `anEmptyStorageListsNothing` | storage vazio lista nada, sem erro |
| `keysAreIndependent` | gravar uma chave não afeta outra |
| `aMissingKeyIsADomainNotFound` | `get` de chave inexistente lança `ResourceNotFoundException` |
| `deletingRemovesTheFileAndDeletingAgainIsNotAnError` | `delete` remove e é idempotente |
| `aStreamThatFailsMidwayLeavesNothingUnderTheKey` | escrita atômica: um stream que falha no meio não deixa nada |
| `keysThatWouldEscapeTheStorageAreRejected` | chaves nulas, em branco, absolutas ou com `..` lançam `IllegalArgumentException` |
| `aSignedUrlIsOptionalButNeverFails` | `signedUrl` devolve vazio ou uma URL, sem lançar exceção |

Um driver novo estende a classe e só implementa `createStorage()`, que devolve uma instância nova e vazia para cada teste. O do S3, resumido:

```java
@Testcontainers
class S3EvidenceStorageIT extends EvidenceStorageContractTest {

    @Container
    static final RustFs RUSTFS = new RustFs();

    @Override
    protected EvidenceStoragePort createStorage() {
        String prefix = "test-" + UUID.randomUUID() + "/evidencias";
        return new S3EvidenceStorage(RUSTFS.client(), RUSTFS.presigner(RUSTFS.endpoint()), "prumo-evidencias", prefix, true);
    }
}
```

Cada teste ganha um prefixo novo no mesmo bucket, o que já mostra que o prefixo isola os dados.

Os testes específicos de cada driver ficam na própria subclasse:

- `LocalDiskEvidenceStorageTest`, com `@TempDir`: além do contrato, verifica que a chave vira um caminho dentro da raiz, que `../` e caminhos absolutos não escapam dela, que o arquivo só aparece completo (temporário + move atômico), que não sobram temporários e que a aplicação não sobe com uma pasta sem permissão de escrita.
- `S3EvidenceStorageIT`, contra um RustFS do Testcontainers (`RustFs`, imagem `rustfs/rustfs`): verifica o objeto gravado debaixo do prefixo com `Content-Type` e `Cache-Control`, que a URL assinada baixa o arquivo e que sem assinatura o bucket recusa, o uso do `public-endpoint` nas URLs, as URLs desligadas, que a listagem ignora outros objetos do bucket, o uso sem prefixo e a falha na subida com bucket inexistente ou credenciais erradas.
- `InMemoryEvidenceStorageTest`, que garante que o fake usado nos testes dos casos de uso (`InMemoryEvidenceStorage`) se comporta como um driver de verdade.

Os testes ponta a ponta sobem a aplicação inteira com o PostgreSQL do Testcontainers:

- `EvidenceIT`, com o driver local numa pasta temporária;
- `S3EvidenceIT`, com o driver `s3` num RustFS: o envio vira um objeto no bucket, o download responde 302 para uma URL assinada que serve a imagem, e remover a história remove o objeto.

Os testes que usam containers terminam em `IT` e rodam no `./mvnw verify` (failsafe). Eles precisam do Docker.
