---
name: android-signing
description: Use para configurar a assinatura persistente e verificar a identidade OAuth de um APK.
---

## Procedimento e limites

Compare com o último APK instalado usando apksigner verify --print-certs. Confira o SHA-256 do certificado e o SHA-1 do cliente Android. Diferencie o certificado público, o hash do arquivo e a chave privada. Nunca troque a chave para contornar uma falha.

## Testes obrigatórios e aprovação

Execute python3 tests/check_android_oauth.py LineVoz.apk e compare pacote, versão e commit com aapt dump badging. Exija login real e atualização sobre a instalação anterior sem perda de dados. Se faltar a chave, interrompa a distribuição.
