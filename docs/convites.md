# Convites para o workspace

Um **convite** é a forma de trazer alguém para um workspace sem criar a conta da pessoa à mão. Um dono ou admin gera um **link**, manda esse link como preferir (chat, e-mail, mensagem) e quem abre o link entra no workspace com o papel escolhido.

Este guia é para quem usa e para quem hospeda o Prumo.

## Sumário

- [Como convidar](#como-convidar)
- [Na interface](#na-interface)
- [Estados de um convite](#estados-de-um-convite)
- [Gerar novo link e revogar](#gerar-novo-link-e-revogar)
- [Aceitar um convite](#aceitar-um-convite)
- [O fluxo completo](#o-fluxo-completo)
- [API](#api)
- [Configuração](#configuração)
- [Segurança](#segurança)
- [Por que não há envio de e-mail](#por-que-não-há-envio-de-e-mail)

## Como convidar

Só **donos e admins** do workspace criam, listam e revogam convites. Um membro comum recebe 403 em todas essas rotas.

Ao criar um convite, você escolhe:

- **O papel:** `MEMBER`, `ADMIN` ou `VIEWER` (só leitura; veja [permissoes.md](permissoes.md)). Um workspace tem um único dono, então `OWNER` nunca pode ser dado por convite (a API responde 422).
- **O e-mail (opcional):**
  - **Sem e-mail**, o convite é de quem tiver o link: a primeira pessoa que aceitar fica com a vaga.
  - **Com e-mail**, só a conta com aquele e-mail pode aceitar. A comparação ignora maiúsculas e espaços nas pontas (`Ada@Example.com ` vale o mesmo que `ada@example.com`).

O Prumo devolve o link **uma única vez**, logo depois de criar. Ele não fica guardado em lugar nenhum (veja [Segurança](#segurança)): copie e mande na hora. Se perder o link, [gere um novo](#gerar-novo-link-e-revogar).

Regras na criação:

- Um e-mail que **já é de um membro** do workspace dá 409.
- Um e-mail que **já tem um convite aberto** (nem aceito nem revogado) no mesmo workspace dá 409. Para mudar o papel, revogue o convite antigo e crie outro.
- Convites sem e-mail não têm esse limite: dá para criar vários links.

## Na interface

Em **Configurações** do workspace, donos e admins veem o cartão **Convites**. Membros comuns não veem esse cartão, e a API recusa as rotas mesmo assim.

1. Preencha o **e-mail** (opcional) e escolha o **papel** (Membro, Admin ou Leitor).
2. Clique em **Gerar link**. O link aparece logo abaixo, já selecionado, com o botão **Copiar** e a data até quando ele vale. Ele só aparece nesse momento: se sair da página sem copiar, use *Gerar novo link*.
3. Em **Convites pendentes** ficam os convites ainda não aceitos nem revogados, com o papel, quem convidou e a data de expiração. Os expirados aparecem marcados.
4. Em cada convite:
   - **Gerar novo link** troca o link (o anterior para de funcionar) e mostra o novo para copiar;
   - **Revogar** pede confirmação e tira o convite da lista.

## Estados de um convite

O estado não é guardado numa coluna. Ele sai das datas do convite, no momento da consulta:

| Estado | Quando | Dá para aceitar? |
|---|---|---|
| `PENDING` | Nem aceito, nem revogado, e dentro da validade | Sim |
| `EXPIRED` | Nem aceito, nem revogado, mas a validade acabou | Não. Um admin pode [gerar um novo link](#gerar-novo-link-e-revogar) |
| `ACCEPTED` | Alguém entrou no workspace com ele | Não. O link vale uma vez só |
| `REVOKED` | Um admin cancelou | Não. É definitivo |

`ACCEPTED` e `REVOKED` são finais. A lista de convites do workspace mostra os que estão `PENDING` ou `EXPIRED`, do mais novo para o mais antigo.

A validade padrão é de **7 dias** a partir da criação (ou do último "gerar novo link") e pode ser mudada na [configuração](#configuração).

## Gerar novo link e revogar

Enquanto um convite não foi aceito nem revogado, um dono ou admin pode:

- **Gerar novo link** (o "reenviar"). O Prumo cria um token novo e a validade recomeça do zero. **O link anterior para de funcionar na hora**, porque só o hash do token novo é aceito daqui em diante. Funciona também num convite expirado, que volta a ficar pendente.
- **Revogar.** O link para de funcionar e o convite sai da lista. Não dá para desfazer; se precisar, crie outro convite.

Por que "reenviar" gera um link novo em vez de mostrar o antigo? Porque o antigo não existe mais em lugar nenhum: o banco só tem o hash dele.

Um convite já aceito ou revogado não pode ganhar link novo nem ser revogado de novo (409).

## Aceitar um convite

Quem recebe o link abre a página do convite (`/convites/<token>`). Sem login, a página já mostra o nome do workspace, o papel, quem convidou e até quando o link vale. Para aceitar:

1. **Sem sessão:** os botões *Entrar* e *Criar uma conta* levam ao login ou ao cadastro com `?next=/convites/<token>`. Depois de entrar (com senha ou com o GitHub) ou de se cadastrar, a pessoa **volta para o convite**. No GitHub, o destino atravessa a ida e volta num cookie curto (`prumo_next`, 10 minutos).
2. **Com sessão:** a página mostra com qual conta a pessoa entrou e o botão *Aceitar convite*.
3. **Aceito:** a pessoa vai direto para o quadro do workspace.

Quando o convite não pode ser usado, a página diz por quê e oferece uma saída: voltar ao início (ou aos workspaces) e pedir um novo link a quem convidou. Para um convite de **outro e-mail**, há também o botão *Entrar com outra conta*, que sai da sessão atual e volta para o login já apontando para o convite.

O destino do `next` só aceita caminhos deste site (começando com `/`, sem `//`, barra invertida ou caracteres de controle). Qualquer outra coisa vira `/`.

O que pode acontecer ao aceitar:

| Situação | Resultado |
|---|---|
| Convite pendente e e-mail certo (ou convite sem e-mail) | A pessoa entra no workspace com o papel do convite. O convite vira `ACCEPTED`. |
| A pessoa **já é membro** do workspace | Nada muda: o papel dela continua o mesmo e o convite **não** é gasto (continua valendo para quem ele foi pensado). A resposta traz `alreadyMember: true`. |
| Convite para **outro e-mail** | 403 com `code: EMAIL_MISMATCH`. O convite continua aberto. A pessoa deve entrar com a conta do e-mail convidado ou pedir um novo convite. |
| Convite **expirado** | 409 com `code: EXPIRED`. |
| Convite **revogado** | 409 com `code: REVOKED`. |
| Convite **já usado** | 409 com `code: ALREADY_USED`. |
| Token que não existe (ou de um link antigo, trocado por "gerar novo link") | 404 genérico. |

**Duas pessoas ao mesmo tempo:** marcar o convite como usado e criar o membro acontecem numa única transação, com um `UPDATE` condicional (`... WHERE accepted_at IS NULL AND revoked_at IS NULL AND token_hash = ? AND expires_at > ?`). Se duas pessoas aceitarem o mesmo link no mesmo instante, só uma ganha; a outra recebe `ALREADY_USED`.

<p align="center">
  <img src="imagens/convite.png" alt="Página do convite com o logo do Prumo, o nome de quem convidou, o workspace, o papel Membro, a validade do link e o botão Aceitar convite" width="60%">
</p>
<p align="center"><sub><b>Página do convite</b>: workspace, papel, quem convidou e até quando o link vale.</sub></p>

## O fluxo completo

```mermaid
sequenceDiagram
    actor Admin
    participant Prumo
    actor Pessoa

    Admin->>Prumo: Cria o convite (papel, e-mail opcional)
    Prumo-->>Admin: Link com o token (mostrado uma vez)
    Admin->>Pessoa: Manda o link (chat, e-mail, ...)
    Pessoa->>Prumo: Abre o link
    Prumo-->>Pessoa: Workspace, papel, quem convidou e estado (rota pública)
    alt Sem sessão
        Pessoa->>Prumo: Entra ou cria a conta
        Prumo-->>Pessoa: Volta para a página do convite
    end
    Pessoa->>Prumo: Aceita
    Prumo->>Prumo: Marca o convite como usado e cria o membro (uma transação)
    Prumo-->>Pessoa: Quadro do workspace
```

## API

Rotas do workspace (exigem o token de acesso de um dono ou admin):

| Ação | Rota |
|---|---|
| Criar um convite | `POST /api/v1/workspaces/{id}/members/invites` com `{"email": "ada@example.com", "role": "MEMBER"}` (`email` é opcional) |
| Listar os convites abertos | `GET /api/v1/workspaces/{id}/members/invites` |
| Gerar novo link | `POST /api/v1/workspaces/{id}/members/invites/{inviteId}/reissue` |
| Revogar | `DELETE /api/v1/workspaces/{id}/members/invites/{inviteId}` |

Criar e gerar novo link respondem `{"invite": {...}, "token": "..."}`. O `token` só aparece nessas duas respostas; a lista nunca o traz.

Rotas do link (o token vai **no corpo**, nunca na URL, para não parar em logs de acesso):

| Ação | Rota | Login |
|---|---|---|
| Ver o convite | `POST /api/v1/public/invites/lookup` com `{"token": "..."}` | Não |
| Aceitar | `POST /api/v1/invites/accept` com `{"token": "..."}` | Sim |

Exemplo com `curl`:

```shell
# Um admin cria o convite
curl -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"role":"MEMBER"}' \
  http://localhost:8080/api/v1/workspaces/$WORKSPACE/members/invites

# Quem recebeu o link aceita
curl -H "Authorization: Bearer $TOKEN_DA_PESSOA" -H "Content-Type: application/json" \
  -d '{"token":"<token do link>"}' \
  http://localhost:8080/api/v1/invites/accept
```

A documentação completa de cada rota está no Swagger (`/swagger-ui.html`), nas seções *Members* e *Invites*.

## Configuração

| Propriedade | Variável de ambiente | Padrão | Para que serve |
|---|---|---|---|
| `app.invites.ttl` | `PRUMO_INVITES_TTL` | `7d` | Quanto tempo um link vale depois de criado (ou do último "gerar novo link"). Aceita `30m`, `12h`, `7d` etc. Um valor zero ou negativo volta para 7 dias. |

**Endereço do link.** O backend devolve só o token, não o link inteiro. Quem monta o link é o front, com o endereço em que ele mesmo está aberto: `<endereço do front>/convites/<token>`. Assim o link sai certo em `localhost`, na [rede local](rede-local.md) ou atrás de um domínio, sem uma configuração a mais para manter em sincronia.

## Segurança

- **Só o hash é guardado.** O token tem 32 bytes aleatórios (256 bits, `SecureRandom`) e vai no link em Base64 URL. O banco guarda o SHA-256 dele (`token_hash`, único), e a busca é sempre pelo hash. Quem lê o banco não consegue montar um link válido.
- **O token não é registrado.** Ele não aparece em logs, em mensagens de erro nem nas respostas de erro, e vai no corpo das requisições, não na URL.
- **Uso único e validade no servidor.** A validade e o estado são conferidos no backend a cada consulta e no aceite. O aceite é um `UPDATE` condicional, então um link nunca é usado duas vezes.
- **Gerar novo link invalida o anterior.** O hash é trocado; o token antigo passa a dar 404.
- **Permissões no servidor.** Criar, listar, gerar novo link e revogar exigem dono ou admin (403 para membros, 404 para quem não é do workspace). Esconder os botões na interface é só conforto.
- **A rota pública mostra o mínimo:** nome do workspace, papel, nome de quem convidou, estado e data de expiração. Não mostra o id do workspace, os membros, o e-mail convidado nem nada além disso.
- **Sem descoberta de contas.** Um token desconhecido dá sempre o mesmo 404, e nenhuma rota de convite diz se um e-mail tem conta no Prumo. O 409 de "e-mail já é membro" só aparece para quem administra aquele workspace, que já vê os membros dele.
- **Um convite por e-mail.** Um índice único parcial no banco (`uq_workspace_invites_open_email`) impede dois convites abertos para o mesmo e-mail no mesmo workspace, mesmo com dois admins clicando ao mesmo tempo.

Excluir o workspace apaga os convites dele (`ON DELETE CASCADE`).

## Por que não há envio de e-mail

O Prumo ainda não envia e-mails: não tem servidor SMTP configurado nem dependência de envio. Por isso o convite produz um **link** que o admin copia e manda como quiser. O e-mail no convite serve para **restringir quem aceita**, não para enviar nada.

Para enviar o convite por e-mail no futuro, o caminho é o mesmo das outras integrações:

1. uma porta de saída na aplicação, por exemplo `InviteNotifierPort` com `send(email, workspaceName, link)`;
2. um adapter em `infrastructure/adapter/out` (SMTP, SES, Resend...) ligado por uma propriedade, como o driver de storage;
3. o `CreateInviteService` e o `ReissueInviteService` chamam a porta quando o convite tem e-mail, logo depois de salvar. O link continua sendo devolvido para o admin, então o envio é um extra, não uma dependência.
