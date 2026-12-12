# LineVoz

Sala privada para até oito jogadores com voz, compartilhamento simultâneo de telas, seleção individual, gravação local e controle de acesso por Google e PIN.

[Abrir LineVoz](https://oanalistapro.github.io/MEU-PDF/) · [Versões estáveis](https://github.com/oanalistapro/MEU-PDF/releases) · [Baixar APK de teste nos artefatos do Actions](https://github.com/oanalistapro/MEU-PDF/actions/workflows/linevoz-apk.yml)

Web em HTML, CSS e JavaScript. Android em Kotlin e Jetpack Compose. A mídia usa WebRTC P2P. A autenticação usa Firebase e a API usa Cloudflare Workers.

## Desenvolvimento

O projeto Android está em `linevoz-android/`. Use JDK 17, Gradle 8.7, SDK 34 e Build Tools 34.0.0. Na raiz do repositório limpo, execute

```sh
export GITHUB_SHA="$(git rev-parse HEAD)"
(cd linevoz-android && gradle --no-daemon :app:assembleDebug)
APK=linevoz-android/app/build/outputs/apk/debug/app-debug.apk
"$ANDROID_HOME/build-tools/34.0.0/apksigner" verify "$APK"
"$ANDROID_HOME/build-tools/34.0.0/aapt" dump badging "$APK" | head -1
```

O sufixo da versão deve coincidir com os 12 primeiros caracteres do commit. A assinatura de depuração de outra máquina pode ser diferente. Não apague dados nem desinstale uma versão existente para contornar conflito de assinatura. O certificado precisa ser aceito pelo OAuth para validar o login.
