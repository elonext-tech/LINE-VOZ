<!-- elonext-design:start -->
<p align="center">
<img src="icon-192.png" alt="LineVoz" width="88">
</p>
<!-- elonext-design:end -->

# LineVoz

<!-- elonext-badges:start -->
[![EloNext Tech](https://img.shields.io/badge/ELONEXT-TECH-111827?style=for-the-badge&logo=github&logoColor=white)](https://github.com/elonext-tech)
[![Linguagem](https://img.shields.io/github/languages/top/elonext-tech/LINE-VOZ?style=for-the-badge&color=2563EB&label=Linguagem)](https://github.com/elonext-tech/LINE-VOZ/search?type=code)
[![Último commit](https://img.shields.io/github/last-commit/elonext-tech/LINE-VOZ/main?style=for-the-badge&color=EA580C&label=%C3%9Altimo%20commit)](https://github.com/elonext-tech/LINE-VOZ/commits/main/)
[![Tamanho](https://img.shields.io/github/repo-size/elonext-tech/LINE-VOZ?style=for-the-badge&color=111827&label=Tamanho)](https://github.com/elonext-tech/LINE-VOZ)
[![Actions](https://img.shields.io/badge/GITHUB-ACTIONS-2563EB?style=for-the-badge&logo=githubactions&logoColor=white)](https://github.com/elonext-tech/LINE-VOZ/actions/workflows/verify.yml)
<!-- elonext-badges:end -->

<!-- elonext-navigation:start -->
[Desenvolvimento](#desenvolvimento) · [Atualização no Android](#atualização-no-android) · [Distribuição](#assinatura-e-distribuição)
<!-- elonext-navigation:end -->


Sala privada para até oito jogadores com voz, compartilhamento simultâneo de telas, seleção individual, gravação local e controle de acesso por Google e PIN.

[Abrir LineVoz](https://oanalistapro.github.io/MEU-PDF/) · [Versões e pré-lançamentos](https://github.com/oanalistapro/MEU-PDF/releases) · [Compilações e testes no Actions](https://github.com/oanalistapro/MEU-PDF/actions/workflows/linevoz-apk.yml)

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

## Atualização no Android

Em versões com o atualizador integrado, use **Ajustes → Atualizações** para consultar versões estáveis. O aplicativo verifica o pacote, a versão, a compatibilidade, o SHA-256 e o certificado antes de abrir a confirmação do Android. Pré-lançamentos ficam fora desse canal. Versões sem esse recurso precisam receber a primeira atualização compatível pelo instalador do Android.

## Assinatura e distribuição

Antes de habilitar a distribuição, restrinja os ambientes `linevoz-signing` e `linevoz-stable` à branch `main` e configure revisores obrigatórios no GitHub. Em `linevoz-signing`, guarde a chave de distribuição do LineVoz 1.3 e os parâmetros como secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` e `ANDROID_KEY_PASSWORD`. Mantenha uma cópia privada cifrada da chave. O certificado público não permite recuperar a chave privada.

A identidade de distribuição 1.3 é diferente da assinatura de teste 1.2.1. Não ofereça atualização direta entre essas identidades. Valide a recuperação da conta e dos dados em aparelho separado antes de qualquer migração autorizada. Não force desinstalação. Preserve o cadastro OAuth anterior e adicione o novo certificado ao mesmo pacote. A opção `--historical` do verificador serve apenas para conferir um APK antigo e é incompatível com `--prepare`.

| Canal do Actions | Uso |
| --- | --- |
| `development` | Valida o código e compila Release sem assinar ou publicar. |
| `testing` | Disparo manual do proprietário em `main`. Assina e confere o APK. O artefato `LineVoz-testing-<SHA>` fica disponível por sete dias. |
| `stable` | Disparo manual do proprietário no mesmo commit de `main`. Promove o APK exato testado após validação e aprovação. |

Siga o [guia de testes](tests/README.md). Execute também `python3 tests/check_updates.py` com JDK 17. Para conferir o artefato extraído na raiz, use `sha256sum -c LineVoz.apk.sha256` e `python3 tests/check_android_oauth.py LineVoz.apk`. Valide em aparelhos o login, o PIN, o acesso administrativo, a mídia nos dois sentidos, a gravação e a atualização com preservação de dados. Com testes críticos pendentes ou falhas, suspenda a promoção.

Para uma promoção autorizada, informe o ID da execução de teste em `testing_run`, o SHA-256 do APK aprovado em `approved_sha256` (64 dígitos hexadecimais minúsculos) e confirme `devices_passed`. A Release inclui `LineVoz.apk`, `LineVoz.apk.sha256` e `update.json`. Confira o download público e o hash antes de divulgar o endereço.
