---
name: android-updater
description: Use ao modificar a consulta, o download ou a instalação pelo Android.
---

## Procedimento e limites

Revise o intervalo de 12 horas, a consulta manual e o adiamento durante chamadas, gravação ou transmissão. Aceite somente versões estáveis do repositório oficial. Verifique pacote, SDK, avanço do código, SHA-256 e assinatura instalada antes de solicitar confirmação ao Android.

## Testes obrigatórios e aprovação

Execute python3 tests/check_updates.py. Teste duas versões com a mesma chave, uma assinatura diferente, APK alterado, cancelamento, rede ausente e permissão negada. Exija preservação da sessão e remoção de temporários. Bloqueie se algum arquivo inválido chegar ao instalador.
