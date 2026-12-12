---
name: multi-stream-rendering
description: Use para a grade, a prévia local, o foco ou a associação de vídeos aos jogadores.
---

## Procedimento e limites

Mapeie uma faixa de vídeo por UID em MainActivity.kt e index.html. Confira a liberação de superfícies ao sair, sem interromper outros participantes. Não use a lista de membros como prova de imagem.

## Testes obrigatórios e aprovação

Execute python3 tests/mesh.py --ui. Teste uma a oito fontes, saída da selecionada e retorno à grade em dois clientes. Exija quadros por fonte, nomes corretos e foco independente. Confirme o resultado também em Android.
