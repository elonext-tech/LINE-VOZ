# LineVoz

Trabalhe no checkout existente. Cada tarefa na nuvem já é isolada. Só crie outro worktree se o usuário pedir. Preserve o trabalho local e mantenha as mudanças no escopo solicitado.

## Mapa do projeto

- A aplicação web está em `index.html`. Sirva apenas os arquivos públicos.
- O Android é compilado a partir de `linevoz-android/`. A referência de CI é [.github/workflows/linevoz-apk.yml](.github/workflows/linevoz-apk.yml).
- O Worker usado pelos clientes é externo. As funções em `firebase/functions/` possuem outro contrato. Não publique um backend para substituir o outro sem verificar a integração.
- Consulte o [guia de testes](tests/README.md) para preparar o ambiente de validação.

## Ferramentas de desenvolvimento

Consulte o [catálogo EloNext](https://github.com/elonext-tech/AI-LABS) e use versões revisadas fora do repositório. Preserve as alterações locais, o contrato de autenticação e os testes. Não inclua skills internas, credenciais ou relatórios privados no Git.

## Entrega

Preserve o custo de infraestrutura de R$ 0 e a autorização pelo servidor. Não exponha credenciais. Confira o diff, execute os testes relacionados e informe o que foi simulado, medido ou ficou pendente. Não atribua resultados de uma versão anterior ao código atual.

## Manutenção do repositório público

- Mantenha regras do Firebase e exportações de dados fora do Git e dos arquivos públicos. Forneça as regras ao proprietário separadamente. Para uso local do CLI, restaure a cópia privada no caminho indicado em firebase/firebase.json. Nunca publique regras de exemplo no banco ativo.

- Antes de cada commit, confira os arquivos rastreados e o diff preparado. Não publique credenciais, dados pessoais, logs, temporários, relatórios internos ou cópias de versões antigas.
- Mantenha OWNER_EMAIL no ambiente privado das Functions. Sem esse valor a ativação inicial fica bloqueada. Preserve a autorização do servidor, a assinatura e os dados existentes.
- Reutilize componentes e preserve a arquitetura existente. Justifique novas dependências. Remova experimentos abandonados após verificar referências e regressões. Preserve testes e workflows.
- Distribua apenas versões estáveis validadas pelo GitHub Releases. Use artefatos temporários do Actions para builds de teste e identifique versão, código e commit.
- Mantenha relatórios, capturas e registros de cada execução fora do repositório. Atualize a documentação existente quando um procedimento mudar.
- Execute `git diff --cached --check` antes de cada commit e `git status --short --branch` ao finalizar. Confira se o diff inclui somente o escopo autorizado.
- Bloqueie a publicação diante de teste crítico pendente, erro conhecido ou divergência de assinatura. Não troque a chave, force a desinstalação ou promova builds de teste automaticamente.
