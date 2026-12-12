---
name: project-preservation
description: Use antes de editar o LineVoz para delimitar o escopo e preservar alterações locais, dados, identidade visual e integrações.
---

# Preservação do projeto

1. Leia `git status --short` e examine o diff nas áreas afetadas. Registre o comportamento esperado e as alterações que já pertenciam ao usuário.
2. Localize a implementação existente. Preserve a sala privada, o limite de oito participantes, a paleta e a animação de entrada. Evite substituir integrações ou redesenhar telas sem solicitação.
3. Não apague contas, arquivos locais ou dados. Não altere certificados, OAuth ou regras de acesso sem necessidade demonstrada.
4. Revise `git diff --stat` e `git diff --check`. Confira também os arquivos novos e selecione apenas os pertinentes ao commit.

## Testes obrigatórios e aprovação

Execute os testes de regressão das áreas afetadas. Exija diff sem erros de formatação e preservação comprovada dos fluxos anteriores.
