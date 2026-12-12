# LineVoz

Trabalhe no checkout existente. Cada tarefa na nuvem já é isolada. Só crie outro worktree se o usuário pedir. Preserve o trabalho local e mantenha as mudanças no escopo solicitado.

## Mapa do projeto

- A aplicação web está em `index.html`. Sirva apenas os arquivos públicos.
- O Android é compilado a partir de `linevoz-android/`. A referência de CI é [.github/workflows/linevoz-apk.yml](.github/workflows/linevoz-apk.yml).
- O Worker usado pelos clientes é externo. As funções em `firebase/functions/` possuem outro contrato. Não publique um backend para substituir o outro sem verificar a integração.
- Consulte o [guia de testes](tests/README.md) para preparar o ambiente de validação.

## Procedimentos por tarefa

Leia os arquivos aplicáveis ao trabalho atual.

- [webrtc-engineer](.agents/skills/webrtc-engineer/SKILL.md) — Use para falhas de voz, compartilhamento, negociação ICE, vídeo ou reconexão no LineVoz.
- [firebase-zero-cost](.agents/skills/firebase-zero-cost/SKILL.md) — Use ao alterar autenticação, acesso à sala, Firestore, sinalização ou frequência das chamadas ao Worker.
- [project-preservation](.agents/skills/project-preservation/SKILL.md) — Use antes de editar o LineVoz para delimitar o escopo e preservar alterações locais, dados, identidade visual e integrações.
- [competitive-benchmarking](.agents/skills/competitive-benchmarking/SKILL.md) — Use para comparar recursos de comunicação, streaming e experiência durante jogos com referências profissionais.
- [regression-tester](.agents/skills/regression-tester/SKILL.md) — Use para verificar correções e registrar evidências de regressão em web, Android, Firebase e WebRTC.
- [demais-skills](.agents/skills/demais-skills/SKILL.md) — Use para empacotar uma entrega Android do LineVoz e verificar origem, versão, integridade e assinatura do APK.

## Entrega

Preserve o custo de infraestrutura de R$ 0 e a autorização pelo servidor. Não exponha credenciais. Confira o diff, execute os testes relacionados e informe o que foi simulado, medido ou ficou pendente. Não atribua resultados de uma versão anterior ao código atual.

## Manutenção do repositório público

- Mantenha regras do Firebase e exportações de dados fora do Git e dos arquivos públicos. Forneça as regras ao proprietário separadamente. Para uso local do CLI, restaure a cópia privada no caminho indicado em firebase/firebase.json. Nunca publique regras de exemplo no banco ativo.

- Antes de cada commit, confira os arquivos rastreados e o diff preparado. Não publique credenciais, dados pessoais, logs, temporários, relatórios internos ou cópias de versões antigas.
- Mantenha OWNER_EMAIL no ambiente privado das Functions. Sem esse valor a ativação inicial fica bloqueada. Preserve a autorização do servidor, a assinatura e os dados existentes.
- Justifique novas dependências. Remova experimentos abandonados após verificar referências e regressões. Preserve testes e workflows.
- Distribua apenas versões estáveis validadas pelo GitHub Releases. Use artefatos temporários do Actions para builds de teste e identifique versão, código e commit.
