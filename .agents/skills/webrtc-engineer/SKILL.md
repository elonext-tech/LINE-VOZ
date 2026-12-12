---
name: webrtc-engineer
description: Use para falhas de voz, compartilhamento, negociação ICE, vídeo ou reconexão no LineVoz.
---

# WebRTC em malha

1. Compare a negociação em `index.html` e `Rtc.kt`. Confira a ordem dos UIDs, a direção dos transceptores e a fila de ICE antes da descrição remota.
2. Isole captura local, sinalização e recepção. Confirme crescimento de framesDecoded e amostras de áudio por UID. Não trate o campo sharing como prova de entrega.
3. Preserve a seleção local e a voz durante troca de foco. Verifique a parada de uma tela com as demais ativas e a entrada tardia.
4. Execute `node tests/rtc.cjs` com as dependências do README. Para mudanças visuais, execute também `python3 tests/mesh.py --ui`. Relate separadamente restrições de NAT, testes sintéticos e conexões reais.

## Testes obrigatórios e aprovação

Confirme voz e quadros crescentes em PC para Android, Android para PC e entre dois Android. Não aprove a distribuição com base somente em fontes sintéticas.
