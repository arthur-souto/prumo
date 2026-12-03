import type { Locale } from "@/i18n/core";

export type TopicId = "inicio" | "historias" | "markdown" | "github" | "sprints" | "evidencias" | "equipe" | "conta";

export type Topic = { id: TopicId; title: string; body: string };

const pt: Topic[] = [
  {
    id: "inicio",
    title: "Primeiros passos",
    body: `Um **workspace** reúne os projetos e as pessoas de um time. Quem cria um workspace vira o dono dele.

- Clique em **Criar workspace** na tela inicial.
- Cada card mostra o progresso, os membros e a data de criação. Clique nele para abrir o quadro.
- Uma história conta como concluída quando está na coluna de concluído do quadro.
- A tecla \`/\` leva o cursor para a busca do topo.`,
  },
  {
    id: "historias",
    title: "Quadro e histórias",
    body: `O quadro começa com quatro colunas, e donos e admins podem mudar a estrutura.

- Arraste os cards para mudar a coluna ou a ordem.
- Filtre por sprint, prioridade, label e responsável.
- Dentro da história ficam a descrição em Markdown, os critérios de aceite, as subtarefas, os comentários e o histórico.
- Se duas pessoas editam a mesma história, o que não conflita é mesclado. Quando as duas mudam o mesmo campo, a tela mostra as diferenças para você decidir.`,
  },
  {
    id: "markdown",
    title: "Histórias em Markdown",
    body: `- **Copiar como Markdown**, dentro da história, copia campos, descrição, critérios e subtarefas.
- **Ver como Markdown** mostra o mesmo texto renderizado ou como código.
- Em **Criar história**, a aba **Markdown** cria a história com critérios e subtarefas a partir de um texto.

\`\`\`markdown
# Título da história

- **Prioridade:** Média
- **Pontos:** 3

## Descrição

O que precisa ser feito.

## Critérios de aceite

- [ ] Primeiro critério

## Subtarefas

- [ ] Primeira subtarefa
\`\`\``,
  },
  {
    id: "github",
    title: "Subtarefas e GitHub",
    body: `1. Salve seu token de acesso do GitHub (escopo \`repo\`) em **Configurações**.
2. Um dono ou admin conecta o repositório na aba **Repositórios** do workspace.
3. Vincule o repositório à história.
4. Em cada subtarefa, use **Criar branch**. Cada subtarefa tem no máximo uma.

Os pull requests são encontrados pela chave no nome da branch ou no título. Com a automação ligada nas configurações do quadro, eles movem a subtarefa conforme são abertos, mergeados ou fechados.`,
  },
  {
    id: "sprints",
    title: "Sprints",
    body: `- Donos e admins criam, iniciam e encerram sprints. Só uma fica ativa por vez.
- Quem trabalha nas histórias pode planejá-las nas sprints.
- Ao encerrar, as histórias que não estão concluídas voltam para o backlog.
- O relatório mostra o burndown, a entrega e os pontos. A velocity compara as sprints.`,
  },
  {
    id: "evidencias",
    title: "Evidências",
    body: `Evidências são imagens que mostram que o trabalho foi feito.

- Dentro da história, clique em **Adicionar imagens**, arraste arquivos ou cole um print.
- Abra a imagem para ligá-la a um critério de aceite ou baixá-la.
- Quem enviou, donos e admins podem remover.`,
  },
  {
    id: "equipe",
    title: "Equipe, convites e papéis",
    body: `Na aba **Membros**, donos e admins geram links de convite no cartão **Convites**. O link vale uma vez, expira em 7 dias por padrão e só aparece na hora em que é gerado.

| Papel | O que pode fazer |
|---|---|
| Dono | Tudo, inclusive excluir o workspace |
| Admin | Tudo, menos excluir o workspace |
| Membro | Lê, comenta e trabalha nas histórias, sem excluí-las |
| Leitor | Só lê |`,
  },
  {
    id: "conta",
    title: "Sua conta",
    body: `Em **Configurações** você troca nome, foto e senha e salva o token do GitHub.

- A foto pode ser PNG, JPEG ou WebP, com até 2 MB.
- Trocar a senha encerra todas as sessões, inclusive a atual.`,
  },
];

const en: Topic[] = [
  {
    id: "inicio",
    title: "Getting started",
    body: `A **workspace** keeps the projects and people of a team together. Whoever creates it becomes its owner.

- Click **Create workspace** on the home page.
- Each card shows progress, members and creation date. Click it to open the board.
- A story counts as done when it is in the done column of the board.
- Press \`/\` to jump to the search at the top.`,
  },
  {
    id: "historias",
    title: "Board and stories",
    body: `The board starts with four columns, and owners and admins can change its structure.

- Drag cards to change their column or order.
- Filter by sprint, priority, label and assignee.
- A story holds its Markdown description, acceptance criteria, subtasks, comments and history.
- When two people edit the same story, changes that do not conflict are merged. When both change the same field, you see the differences and decide.`,
  },
  {
    id: "markdown",
    title: "Stories in Markdown",
    body: `- **Copy as Markdown**, inside a story, copies fields, description, criteria and subtasks.
- **View as Markdown** shows the same text rendered or as code.
- In **Create story**, the **Markdown** tab creates a story with criteria and subtasks from text. Field and section names work in English or Portuguese.

\`\`\`markdown
# Story title

- **Priority:** Medium
- **Points:** 3

## Description

What needs to be done.

## Acceptance criteria

- [ ] First criterion

## Subtasks

- [ ] First subtask
\`\`\``,
  },
  {
    id: "github",
    title: "Subtasks and GitHub",
    body: `1. Save your GitHub access token (\`repo\` scope) in **Settings**.
2. An owner or admin connects the repository in the **Repositories** tab of the workspace.
3. Link the repository to the story.
4. On each subtask, use **Create branch**. A subtask has at most one.

Pull requests are found by the key in the branch name or title. With automation turned on in the board settings, they move the subtask as they are opened, merged or closed.`,
  },
  {
    id: "sprints",
    title: "Sprints",
    body: `- Owners and admins create, start and close sprints. Only one is active at a time.
- Anyone who works on stories can plan them into sprints.
- Closing a sprint returns unfinished stories to the backlog.
- The report shows burndown, delivery and points. Velocity compares sprints.`,
  },
  {
    id: "evidencias",
    title: "Evidence",
    body: `Evidence is an image showing that the work was done.

- Inside a story, add images, drag files or paste a screenshot.
- Open an image to link it to an acceptance criterion or download it.
- The uploader, owners and admins can remove it.`,
  },
  {
    id: "equipe",
    title: "Team, invites and roles",
    body: `In the **Members** tab, owners and admins create invite links. A link works once, expires in 7 days by default and is only shown when it is created.

| Role | What they can do |
|---|---|
| Owner | Everything, including deleting the workspace |
| Admin | Everything except deleting the workspace |
| Member | Reads, comments and works on stories, without deleting them |
| Viewer | Reads only |`,
  },
  {
    id: "conta",
    title: "Your account",
    body: `In **Settings** you change your name, picture and password, and save your GitHub token.

- Pictures can be PNG, JPEG or WebP, up to 2 MB.
- Changing the password ends every session, including the current one.`,
  },
];

export const topics: Record<Locale, Topic[]> = { pt, en };
