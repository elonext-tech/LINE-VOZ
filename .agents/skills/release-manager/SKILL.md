---
name: release-manager
description: Use para preparar artefatos de teste e promover uma versão estável.
---

## Procedimento e limites

Confira a revisão limpa e o sufixo de 12 caracteres no versionName. Vincule o artefato ao commit, execução de origem, versionCode e sha256sum. Valide a assinatura com android-signing. Nunca promova builds de depuração ou recompile na promoção.

## Testes obrigatórios e aprovação

Execute a regressão e confira o conteúdo de cada ZIP. Exija testes críticos em aparelho e aprovação para promover os mesmos bytes. Após publicação autorizada, confira o hash do download, a tag estável, LineVoz.apk e update.json antes de divulgar o link.
