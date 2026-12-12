# Consumo estimado de Firebase e Cloudflare

[Auditoria](AUDITORIA.md) · [Comparação](BENCHMARK.md) · [Testes](TESTES.md) · [Consumo](CONSUMO_FIREBASE.md)

Resultados referentes ao [commit 156f3cb](https://github.com/oanalistapro/MEU-PDF/commit/156f3cb4e6c1df7aa1aad7a07925021d067c0163).

Execute `python3 tests/capacity.py` na raiz para reproduzir o [modelo](../tests/capacity.py). Consulte as [fontes e limitações](BENCHMARK.md#fontes-e-limites-da-pesquisa) antes de usar as projeções.

## Consumo simulado

O script tests/capacity.py modela 3 h por dia e 20 dias. Cada célula apresenta dia / mês. A implementação Firebase limita uma sessão a 120 minutos. Assumi duas entradas por dia, sem alterar a política. Uma malha tem n(n−1)/2 pares. Cada negociação considera duas descrições e seis candidatos por par. São duas rodadas normais ou dez sob estresse, dois lotes de confirmações por usuário por rodada, dez operações auxiliares por usuário por dia, consulta a cada 6 s e pulso a cada 30 s, com 20 s de consultas a cada 1,5 s por rodada. Não inclui preflight, reenvios extras, outros apps ou ações administrativas adicionais.

| Medida | 6 pessoas | 8 pessoas | Estresse com 8 |
|---|---:|---:|---:|
| Pares simultâneos | 15 | 28 | 28 |
| Sinais | 240 / 4.800 | 448 / 8.960 | 2.240 / 44.800 |
| Consultas de sala | 10.920 / 218.400 | 14.560 / 291.200 | 15.200 / 304.000 |
| Requisições Worker | 13.404 / 268.080 | 18.000 / 360.000 | 20.560 / 411.200 |
| Fração diária Worker Free | 13,40% | 18,00% | 20,56% |
| CPU ilustrativa a 1 ms por chamada, em segundos | 13,40 / 268,08 | 18 / 360 | 20,56 / 411,20 |
| Leituras hipotéticas | 13.320 / 266.400 | 17.888 / 357.760 | 20.320 / 406.400 |
| Gravações hipotéticas | 2.448 / 48.960 | 3.392 / 67.840 | 5.184 / 103.680 |
| Exclusões hipotéticas | 252 / 5.040 | 464 / 9.280 | 2.256 / 45.120 |
| Sinais a 2 KiB cada, KiB gerados | 480 / 9.600 | 896 / 17.920 | 4.480 / 89.600 |
| Contas ativas por dia / mês, mesma equipe | 6 / 6 | 8 / 8 | 8 / 8 |
| Tráfego total por pessoa, GB | 6,48 / 129,6 | 8,32 / 166,32 | 8,32 / 166,32 |

O tráfego assume um vídeo principal de 1 Mbit/s, demais a 0,3, áudio a 0,04 por par, escolhas distribuídas e upload igual ao download. Sem foco, 7 vídeos de 1 Mbit/s mais áudio podem consumir 7,28 Mbit/s em cada sentido, cerca de 19,66 GB por pessoa em 3 h. Não inclui cabeçalhos, perdas nem reconexões. As trocas de foco usam o próprio WebRTC.

Não há telemetria do Worker. A hipótese Firestore soma uma leitura por consulta, sinal e pulso, uma gravação por sinal e pulso mais oito por usuário, exclusão de cada sinal e duas por usuário. Se cada consulta ler oito membros em vez de um documento, só as consultas do cenário máximo custariam 116.480 leituras/dia. Se o Worker não usar Firestore, essa parcela pode ser zero. O espaço persistente depende da retenção e dos índices. Mídia enviada ao Firestore pelo cliente é zero. Uma autenticação diária por conta daria 120 ou 160 autenticações no mês. Sessões persistentes podem reduzir esse número.

Workers Free publica 100.000 requisições/dia e 10 ms de CPU por requisição. A meta é menos de 70.000 no total compartilhado. A Central estima o ritmo básico, sem as negociações, e conta tentativas locais em memória desde a abertura, reiniciando por dia UTC. Os níveis de 50%, 70%, 85% e 95% são indicativos locais. Aos dois últimos, consultas estáveis passam a 10 e 15 s. Pulsos e autorização continuam. Um cliente isolado não conhece a margem da conta inteira. Não há bloqueio automático global. Os limites reais de Spark, Firestore e Authentication não puderam ser consultados nesta rede. Sem denominador oficial confirmado, não atribuo percentual a eles. O custo incremental previsto é **R$ 0**, sem faturamento novo, sujeito às cotas existentes. Não houve ativação de Blaze, novos servidores ou publicação de funções.
