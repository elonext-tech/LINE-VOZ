---
name: performance-engineer
description: Use para medir carga de mídia, uso de recursos e frequência de consultas.
---

## Procedimento e limites

Fixe aparelho, conexão, duração e número de participantes. Comece em 720p a 30 FPS. Colete quadros por segundo, bytes, CPU e chamadas antes e depois. Não converta previsões de capacidade em medições de produção.

## Testes obrigatórios e aprovação

Execute python3 tests/capacity.py e node tests/rtc.cjs --duplex. Compare resultados com a linha de base. Exija estabilidade de voz, ausência de consultas redundantes e consumo dentro das cotas gratuitas.
