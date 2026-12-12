---
name: firebase-zero-cost
description: Use ao alterar autenticação, acesso à sala, Firestore, sinalização ou frequência das chamadas ao Worker.
---

# Operação sem cobrança

1. Identifique o backend da operação. Os clientes chamam o Worker externo. Não presuma que as funções em firebase/functions representam o servidor publicado.
2. Preserve a autorização pelo servidor, o limite de tentativas, a expiração e a validação de membros. Use dados de teste isolados.
3. Execute `node --test tests/firebase.test.cjs` com NODE_PATH configurado e `python3 tests/capacity.py`. Compare o número de operações com o modelo de capacidade e documente mudanças nas hipóteses.
4. Confira cotas oficiais e uso compartilhado quando disponíveis. Marque números desconhecidos. Não ative faturamento, serviços pagos ou armazenamento remoto de mídia.

## Testes obrigatórios e aprovação

Exija os testes acima aprovados, manutenção do controle de acesso e nenhuma nova cobrança. Se a estimativa exceder a cota, suspenda a mudança.
