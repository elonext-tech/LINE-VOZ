---
name: demais-skills
description: Use para empacotar uma entrega Android do LineVoz e verificar origem, versão, integridade e assinatura do APK.
---

# Entrega Android

1. Confira se o código a distribuir corresponde ao commit indicado. Use o Gradle de linevoz-android e a versão do SDK especificada no README.
2. Na raiz de uma revisão limpa, exporte `GITHUB_SHA=$(git rev-parse HEAD)`. Siga a compilação do README e verifique o resultado em app/build/outputs/apk/debug.
3. Compare o sufixo de versionName com os 12 primeiros caracteres do commit usando aapt. Rode apksigner verify e sha256sum no APK final.
4. Identifique o tipo de assinatura sem distribuir chaves. Teste os arquivos ZIP e exclua credenciais, arquivos .env e caches. Só informe instalação no dispositivo quando ela tiver sido verificada.
