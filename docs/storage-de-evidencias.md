# Storage de evidências

Como o Prumo guarda os arquivos das [evidências](evidencias.md), e como adicionar um novo lugar para guardá-los.

O Prumo é auto-hospedado e não pode depender de um serviço pago. Por isso o armazenamento é **plugável**:

- o padrão é o **disco local** (um volume Docker);
- outros storages (S3 compatível, como Cloudflare R2, Backblaze B2 ou MinIO) entram como novos *drivers*, **sem mudar o domínio, os casos de uso nem os controllers**.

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
        S[S3EvidenceStorage<br/>driver = s3, futuro]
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
    S --> B[(bucket)]
    J --> DB[(PostgreSQL)]
```

O banco guarda só a **chave relativa** (`storage_key`, por exemplo `2026/11/<uuid>.png`). A chave é opaca: cada driver decide como ela vira um caminho em disco ou um objeto num bucket. Por isso o banco nunca tem URL nem caminho absoluto, e trocar de driver é uma questão de copiar os arquivos mantendo as chaves.

As regras de arquitetura do projeto (ArchUnit) garantem que `domain` e `application` não importam nada de `infrastructure`.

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
    P-->>S: gravado (temporário + move atômico)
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
    actor U as Usuário
    participant C as EvidenceController
    participant S as GetEvidenceContentService
    participant P as EvidenceStoragePort
    U->>C: GET .../evidences/{id}/content
    C->>S: execute
    S->>S: confere que o usuário é membro do workspace da evidência
    S->>P: signedUrl(chave, ttl)
    alt o driver oferece URL assinada
        P-->>S: URL temporária
        C-->>U: 302 Location: URL
    else Optional.empty() (disco local)
        S->>P: get(chave)
        P-->>S: stream + tamanho
        C-->>U: 200 com Content-Type, Content-Length,<br/>Cache-Control: private e nosniff
    end
```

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

## Como adicionar um novo storage

O exemplo usa um driver S3 compatível, mas os passos são os mesmos para qualquer outro.

### 1. Implemente a porta

Crie a classe em `infrastructure/adapter/out/storage`:

```java
public class S3EvidenceStorage implements EvidenceStoragePort {

    @Override
    public void put(String key, InputStream content, String contentType) { /* PutObject */ }

    @Override
    public StoredFile get(String key) { /* GetObject; NoSuchKey -> ResourceNotFoundException */ }

    @Override
    public void delete(String key) { /* DeleteObject */ }

    @Override
    public Stream<String> keysStoredBefore(Instant cutoff) { /* ListObjectsV2 paginado, filtrando por LastModified */ }

    @Override
    public Optional<URI> signedUrl(String key, Duration ttl) { /* presigned GET */ }
}
```

Cuidados:

- `put` precisa ser atômico. No S3, um `PutObject` já é; no disco, use temporário + `Files.move` com `ATOMIC_MOVE`.
- Se o stream lançar uma exceção no meio (o limite de tamanho faz isso), nada pode ficar gravado.
- `get` de uma chave que não existe lança `ResourceNotFoundException`.
- Recuse chaves que escapem da área do driver.
- `keysStoredBefore` deve ser preguiçoso (paginar a listagem conforme o `Stream` é consumido), porque um bucket pode ter muitos objetos.

### 2. Registre o bean com `@ConditionalOnProperty`

Em `infrastructure/config/StorageConfig`:

```java
@Bean
@ConditionalOnProperty(prefix = "app.storage", name = "driver", havingValue = "s3")
EvidenceStoragePort s3EvidenceStorage(StorageProperties properties) {
    return new S3EvidenceStorage(/* cliente e bucket a partir das propriedades */);
}
```

Só um driver vira bean, de acordo com `app.storage.driver`. O `local` usa `matchIfMissing = true` e continua sendo o padrão.

### 3. Adicione as propriedades

Acrescente os campos do driver em `StorageProperties` (por exemplo um record aninhado `S3(String endpoint, String bucket, String region)`), com padrões no construtor compacto, e as linhas em `application.yaml` com variáveis de ambiente:

```yaml
app:
  storage:
    s3:
      endpoint: ${PRUMO_STORAGE_S3_ENDPOINT:}
      bucket: ${PRUMO_STORAGE_S3_BUCKET:}
```

Credenciais vêm só de variáveis de ambiente, nunca de arquivos versionados.

### 4. Teste com o teste de contrato

O teste de contrato abstrato verifica o comportamento que a porta promete (gravar, ler, apagar, chave inexistente, chave inválida, escrita atômica). Um novo driver estende esse teste e só diz como criar a instância. Veja a seção [Teste de contrato](#teste-de-contrato).

### 5. Documente

- Acrescente as propriedades na tabela de configuração de [evidencias.md](evidencias.md#configuração).
- Diga em que cenários o driver serve (réplicas, serverless) e como fazer backup dos arquivos dele.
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

Um driver novo estende a classe e só implementa `createStorage()`, que devolve uma instância nova e vazia para cada teste:

```java
class S3EvidenceStorageTest extends EvidenceStorageContractTest {

    @Override
    protected EvidenceStoragePort createStorage() {
        return new S3EvidenceStorage(/* cliente apontando para um MinIO do Testcontainers, bucket novo */);
    }
}
```

Os testes específicos do driver ficam na própria subclasse. Hoje há duas:

- `LocalDiskEvidenceStorageTest`, com `@TempDir`: além do contrato, verifica que a chave vira um caminho dentro da raiz, que `../` e caminhos absolutos não escapam dela, que o arquivo só aparece completo (temporário + move atômico), que não sobram temporários e que a aplicação não sobe com uma pasta sem permissão de escrita.
- `InMemoryEvidenceStorageTest`, que garante que o fake usado nos testes dos casos de uso (`InMemoryEvidenceStorage`) se comporta como um driver de verdade.

Os testes ponta a ponta (`EvidenceIT`) sobem a aplicação com o driver local numa pasta temporária e o PostgreSQL do Testcontainers.
