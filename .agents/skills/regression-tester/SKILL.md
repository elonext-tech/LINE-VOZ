---
name: regression-tester
description: Use para verificar correções e registrar evidências de regressão em web, Android, Firebase e WebRTC.
---

# Testes de regressão

1. Registre `git rev-parse HEAD` e o estado local. Use o README para configurar as dependências. Se possível, reproduza a falha antes da edição.
2. Execute `node --test tests/web.test.mjs tests/firebase.test.cjs`. Verifique a quantidade de casos e o código de saída.
3. Para mídia, valide 2, 4, 6 e 8 participantes com `node tests/rtc.cjs`. Para interface, use `python3 tests/mesh.py --ui`. O modo sem --ui depende de ICE local.
4. Compile o Android quando afetado. Registre em relatório privado fora do repositório versões, testes aprovados, falhas e pendências. Separe simulação de API, mídia nativa, testes de aparelho e produção.

## Testes obrigatórios e aprovação

Exija resultados reproduzíveis para a revisão avaliada. Mantenha a publicação bloqueada se houver falha ou teste crítico pendente.
