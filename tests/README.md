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
