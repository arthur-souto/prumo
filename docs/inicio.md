# Tela inicial

A rota `/` reúne os workspaces de quem está logado.

![Tela inicial do Prumo no tema claro, com a saudação Olá, Arthur, o resumo 12 de 16 histórias concluídas e 4 em aberto, o botão Criar workspace, uma ilustração isométrica de um time diante de um quadro, a busca, os cards dos workspaces Prumo e HexBank com progresso e membros e o card Criar novo workspace](imagens/inicio.png)

## O que aparece

- **Saudação e resumo:** o primeiro nome de quem está logado, quantas histórias estão concluídas e quantas estão em aberto, somando todos os workspaces, e o botão **Criar workspace**.
- **Cards dos workspaces:** nome, foto, seu papel, histórias concluídas com o percentual, até quatro membros (os demais viram `+N`) e a data de criação. O card leva ao quadro.
- **Criar novo workspace:** o card tracejado no fim da lista abre o mesmo formulário do botão.
- **Dicas:** atalhos para a aba **Documentação** (`/docs`). O texto dela fica em `frontend/src/app/(app)/docs/content.ts`, em português e inglês.
- **Busca:** filtra os cards por nome ou slug. A busca do topo e o endereço `/?q=...` preenchem o mesmo campo.

## Como os números são calculados

- Uma história está concluída quando está na coluna do tipo `DONE`. Se o quadro não tiver essa coluna, vale a última.
- Em aberto é o total menos as concluídas.
- Se os dados dos workspaces não carregarem, aparece a tela de erro.

## Requisições

- A tela faz três requisições ao backend, qualquer que seja o número de workspaces: `GET /api/v1/users/me`, `GET /api/v1/workspaces` (menu lateral) e `GET /api/v1/workspaces/overview` (cards e resumo).
- `overview` devolve, por workspace, os dados do card: total de histórias, quantas estão concluídas e os membros, sem e-mail. Ele só lê: não cria o quadro de um workspace que ainda não foi aberto.
- Os cards não pré-carregam o quadro (`prefetch={false}`); a busca acontece no clique.

## Estados vazios

Sem nenhum workspace, a tela convida a criar o primeiro. Quando a busca não encontra nada, ela diz qual termo foi procurado.

## Ilustrações

Ficam em `frontend/public/illustrations/`: `hero.svg`, `empty-workspaces.svg` e `empty-search.svg`. São decorativas, não recebem cliques e a do topo não aparece em telas estreitas.
