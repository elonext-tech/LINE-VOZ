---
name: cloudflare-engineer
description: Use para revisar o contrato entre Api.kt, index.html e o Worker externo.
---

## Procedimento e limites

Compare ações, sessão, token, timeout e tratamento de erros entre os clientes. Isole o backend em testes. O ponto de entrada de wrangler.toml não está neste checkout. Não publique outro Worker em seu lugar.

## Testes obrigatórios e aprovação

Execute node --test tests/web.test.mjs. Teste com respostas controladas de sucesso, acesso negado, expiração e indisponibilidade. Exija que os clientes descartem respostas de sessões antigas e não exponham tokens.
