## Testes locais

Com Node 22, instale as dependências de teste em uma pasta externa. Os testes de Firebase simulam o armazenamento e não solicitam credenciais.

```sh
QA=$(mktemp -d)
npm ci --prefix firebase/functions --ignore-scripts --no-audit --no-fund
npm install --prefix "$QA" --no-audit --no-fund @roamhq/wrtc@0.10.0
export NODE_PATH="$PWD/firebase/functions/node_modules:$QA/node_modules"
node --test tests/web.test.mjs tests/firebase.test.cjs
node tests/rtc.cjs
python3 tests/capacity.py
python3 tests/mesh.py --ui
```

O último teste requer Playwright Python e Chromium em /usr/bin/chromium. Ele injeta mídia sintética na interface e simula a API. Sem --ui, testa também WebRTC entre páginas, o que exige ICE local permitido. Os testes não publicam serviços.

Para medir as duas direções com início tardio da segunda fonte, execute `node tests/rtc.cjs --duplex`. Com `--duplex --reverse`, o ofertante já tem a faixa ligada antes de produzir o primeiro quadro. A sequência começa em 1280 × 720 com meta de 30 FPS. Os contadores são cumulativos da conexão local. As fontes são sintéticas. Em um aparelho autorizado, confira a versão em Ajustes e use `adb logcat -s LineVozRTC` durante a transmissão para comparar captura, codificação e envio com os contadores do navegador.
