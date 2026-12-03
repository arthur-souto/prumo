# Como contribuir

Obrigado pelo interesse no Prumo. Correções, melhorias e documentação são bem-vindas.

Para uma falha de segurança, não abra uma issue: siga o [SECURITY.md](SECURITY.md).

## Antes de começar

- Para algo pequeno (um bug, um texto), pode abrir o pull request direto.
- Para uma funcionalidade ou mudança de comportamento, abra uma issue antes, para combinarmos o caminho.
- Bibliotecas novas também são combinadas antes.

## Ambiente

Você precisa de Java 25, Node 26 (a versão está em `frontend/.nvmrc`) e Docker. O passo a passo, com as chaves e o login com GitHub, está no [Guia de desenvolvimento](docs/guia-de-desenvolvimento.md).

## Arquitetura do back end

O back end é hexagonal, com as dependências sempre no sentido `infrastructure` → `application` → `domain`:

- **`domain`:** o modelo, sem Spring, JPA ou Jackson. A validação da entrada fica nas requisições da camada web, não nas classes de domínio.
- **`application`:** os casos de uso e as portas. A autorização fica aqui.
- **`infrastructure`:** controllers, persistência, integrações e configuração. Os casos de uso são registrados em `UseCaseConfig`.

Os testes em `src/test/java/io/github/arthursouto/prumo/architecture` quebram o build quando essas regras são violadas (veja [Fitness functions](README.md#fitness-functions)).

## Convenções

- Código em inglês. Prefira nomes claros a comentários.
- Siga o estilo do arquivo em que está mexendo.
- Mudanças no banco entram numa migration nova do Flyway; não edite uma migration já publicada.
- Textos da interface existem em inglês e português (`frontend/src/i18n`).
- O front usa uma versão do Next.js com mudanças importantes; consulte os guias em `frontend/node_modules/next/dist/docs/`.
- Não desative regras do lint sem explicar o motivo no pull request.
- Atualize o README ou `docs/` quando o comportamento mudar.

## Antes de abrir o pull request

Rode as mesmas verificações do CI:

```shell
./mvnw verify        # testes unitários e de integração (precisa do Docker)
```

```shell
cd frontend
npm ci
npm run lint
npm run typecheck
npm run coverage
npm run build
```

Se mexer em um `Dockerfile` ou no compose, confira também o começo rápido:

```shell
docker compose -f docker-compose.quickstart.yml up -d --build --wait
```

## Pull requests

- Crie uma branch a partir da `main` e mantenha o PR pequeno, com um assunto só.
- Commits em inglês, com o tipo entre parênteses: `(feat): ...`, `(fix): ...`, `(chore): ...`, `(docs): ...`.
- Descreva o que muda, o que ficou de fora e como foi testado. Em mudanças de tela, anexe capturas sem dados pessoais.
- Toda mudança de comportamento vem com teste.

Ao contribuir, você concorda que a sua contribuição é distribuída sob a [licença MIT](LICENSE) do projeto.
