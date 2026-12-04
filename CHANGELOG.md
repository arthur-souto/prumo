# Mudanças

O Prumo segue o [versionamento semântico](https://semver.org/lang/pt-BR/).

## Não lançado

### Added

- Tokens de acesso pessoais com escopo (só leitura ou leitura e escrita), validade e revogação, para scripts e agentes de IA.
- Servidor MCP somente leitura em `/mcp`, para agentes de IA lerem workspaces, quadro e histórias; o front repassa a rota, inclusive no app instalado com o Docker.
- Aba **Agentes de IA** no menu, com o endereço, as ferramentas e os agentes que se conectaram.

## 1.0.0

Primeira versão pública: gestão de projetos para times de software, com o GitHub dentro do fluxo.

### Planejamento e quadro

- Workspaces com quadro Kanban: arrastar e soltar, colunas configuráveis, filtros por sprint, prioridade, label e responsável, e busca com sugestões.
- Histórias com critérios de aceite, subtarefas, comentários em Markdown e histórico de atividade.
- Sprints com planejamento, burndown, velocity e relatório de encerramento.
- Histórias em Markdown, de ida e volta: copie uma história inteira ou crie uma colando o texto.
- Tela inicial com o progresso de cada workspace e aba de documentação dentro do app.

### GitHub

- Branch por subtarefa, uma de cada vez ou várias de uma vez.
- Pull requests com o estado em cada subtarefa e, com a automação ligada, movendo subtarefas e histórias.
- Login com GitHub, opcional, e vínculo com uma conta existente.

### Trabalho em equipe

- Papéis de dono, admin, membro e leitor, verificados no servidor.
- Convites por link, gestão de membros e perfil com foto.
- Quadro ao vivo, presença e edição simultânea sem sobrescrever o trabalho de ninguém.
- Evidências em histórias e subtarefas, ligadas aos critérios de aceite, em disco ou num bucket S3.

### Instalação

- O app inteiro sobe com um comando, só com o Docker ([guia do app](docs/guia-do-app.md)).
- Interface em português e inglês, com tema claro e escuro.

### Limites conhecidos

- Feito para **uma instância** do back end e uma do front ([detalhes](README.md#uma-réplica-só)).
- Os convites são por link; o app não envia e-mail.
- Não há transferência de posse de um workspace.
- As evidências não têm miniaturas próprias nem cota por workspace.
- A instalação em Docker foi testada em macOS (com Colima) e no Linux do CI; não foi testada no Windows.
