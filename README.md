# LineVoz 1.1.0

Sala privada para até oito jogadores. A voz e o vídeo trafegam entre os participantes via WebRTC. O login usa Google e Firebase. Os clientes chamam uma API externa no Cloudflare Workers.

[Auditoria](docs/AUDITORIA.md) · [Comparação](docs/BENCHMARK.md) · [Testes](docs/TESTES.md) · [Consumo](docs/CONSUMO_FIREBASE.md)

Consulte as [instruções de contribuição](AGENTS.md) para escolher os procedimentos de revisão.

## Uso

- Entre com Google. O servidor verifica a conta e o PIN. A Central ADM depende da autorização do servidor.
- Use Tela para iniciar uma captura. Uma captura ativa no aparelho não comprova entrega. A grade remota usa estatísticas de decodificação.
- Toque em um vídeo para destacar ou voltar à grade. Um toque duplo abre tela cheia. No Android, Voltar sai do cinema. Na web, use Esc.
- Toque no participante no Android ou use Silenciar na web para controlar o som local. O volume individual fica em Opções no Android. No modo de pressionar para falar, segure Falar no APK ou a barra de espaço com a página ativa e fora dos campos e botões.
- Grave somente com autorização dos participantes. Selecione a tela antes de começar. No Android, use Opções e escolha o arquivo MP4 de vídeo sem som. Na web, a gravação usa o vídeo e o áudio disponível do participante selecionado. Na ausência de foco, a prioridade é a captura local, depois o primeiro vídeo.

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

Para a web, sirva somente index.html, ícones e arquivos públicos em uma origem HTTPS autorizada. Não exponha .git, .env ou a pasta firebase. A raiz contém configurações Gradle antigas. A compilação oficial usa o subdiretório Android. O arquivo worker.js indicado em wrangler.toml não veio no repositório. Não use Wrangler para substituir a API em produção.

## Testes locais

Com Node 22, instale as dependências de teste em uma pasta externa. Os testes de Firebase simulam o armazenamento e não solicitam credenciais.

```sh
QA=$(mktemp -d)
npm install --prefix "$QA" --no-audit --no-fund firebase-admin@13.10.0 firebase-functions@6.6.0 @firebase/database-types@1.0.22 @roamhq/wrtc@0.10.0
export NODE_PATH="$QA/node_modules"
node --test tests/web.test.mjs tests/firebase.test.cjs
node tests/rtc.cjs
python3 tests/capacity.py
python3 tests/mesh.py --ui
```

O último teste requer Playwright Python e Chromium em /usr/bin/chromium. Ele injeta mídia sintética na interface e simula a API. Sem --ui, testa também WebRTC entre páginas, o que exige ICE local permitido. Os testes não publicam serviços.
