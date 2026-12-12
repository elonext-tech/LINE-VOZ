---
name: android-engineer
description: Use ao alterar Kotlin, Compose, permissões ou ciclo de vida do APK.
---

## Procedimento e limites

Preserve com.linevoz.com e a compatibilidade desde a API 26. Verifique o ciclo de vida da Activity, do serviço e das projeções antes de alterar estado. Não solicite permissões alheias à ação.

## Testes obrigatórios e aprovação

Compile com :app:clean :app:assembleDebug. Valide em Android a rotação, a ida ao segundo plano e o retorno, com permissões concedidas e negadas. Aprove se a sessão e a mídia forem preservadas ou encerradas pela ação esperada.
