# LineVoz

Trabalhe no checkout existente. Cada tarefa na nuvem já é isolada. Só crie outro worktree se o usuário pedir. Preserve o trabalho local e mantenha as mudanças no escopo solicitado.

## Mapa do projeto

- A aplicação web está em `index.html`. Sirva apenas os arquivos públicos.
- O Android é compilado a partir de `linevoz-android/`. A referência de CI é [.github/workflows/linevoz-apk.yml](.github/workflows/linevoz-apk.yml).
- O Worker usado pelos clientes é externo. As funções em `firebase/functions/` possuem outro contrato. Não publique um backend para substituir o outro sem verificar a integração.
- Consulte o [guia de testes](tests/README.md) para preparar o ambiente de validação.

## Procedimentos por tarefa

Leia somente as skills pertinentes. Comece por [project-preservation](.agents/skills/project-preservation/SKILL.md). Para trabalho paralelo autorizado, defina um responsável por arquivo e separe implementação e revisão.

- [android-engineer](.agents/skills/android-engineer/SKILL.md) — Use ao alterar Kotlin, Compose, permissões ou ciclo de vida do APK.
- [android-signing](.agents/skills/android-signing/SKILL.md) — Use para configurar a assinatura persistente e verificar a identidade OAuth de um APK.
- [android-updater](.agents/skills/android-updater/SKILL.md) — Use ao modificar a consulta, o download ou a instalação pelo Android.
- [cloudflare-engineer](.agents/skills/cloudflare-engineer/SKILL.md) — Use para revisar o contrato entre Api.kt, index.html e o Worker externo.
- [competitive-benchmarking](.agents/skills/competitive-benchmarking/SKILL.md) — Use para comparar recursos de comunicação, streaming e experiência durante jogos com referências profissionais.
- [firebase-zero-cost](.agents/skills/firebase-zero-cost/SKILL.md) — Use ao alterar autenticação, acesso à sala, Firestore, sinalização ou frequência das chamadas ao Worker.
- [github-maintainer](.agents/skills/github-maintainer/SKILL.md) — Use para limpar o repositório, revisar caminhos ou manter Actions e Pages.
- [multi-stream-rendering](.agents/skills/multi-stream-rendering/SKILL.md) — Use para a grade, a prévia local, o foco ou a associação de vídeos aos jogadores.
- [performance-engineer](.agents/skills/performance-engineer/SKILL.md) — Use para medir carga de mídia, uso de recursos e frequência de consultas.
- [regression-tester](.agents/skills/regression-tester/SKILL.md) — Use para verificar correções e registrar evidências de regressão em web, Android, Firebase e WebRTC.
- [release-manager](.agents/skills/release-manager/SKILL.md) — Use para preparar artefatos de teste e promover uma versão estável.
- [security-auditor](.agents/skills/security-auditor/SKILL.md) — Use ao revisar autorização, dados sensíveis, instalador ou workflows com acesso privilegiado.
- [ui-ux-designer](.agents/skills/ui-ux-designer/SKILL.md) — Use para redesenhar o acesso, o menu ou controles da sala.
- [webrtc-engineer](.agents/skills/webrtc-engineer/SKILL.md) — Use para falhas de voz, compartilhamento, negociação ICE, vídeo ou reconexão no LineVoz.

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
