# Comparação e decisões de engenharia

[Auditoria](AUDITORIA.md) · [Comparação](BENCHMARK.md) · [Testes](TESTES.md) · [Consumo](CONSUMO_FIREBASE.md)

Resultados referentes ao [commit 156f3cb](https://github.com/oanalistapro/MEU-PDF/commit/156f3cb4e6c1df7aa1aad7a07925021d067c0163).

## Comparação e decisões

A comparação é documental e comportamental. Não houve medição de latência, CPU ou memória dos concorrentes. A significa implementação local direta, B adaptação limitada e C descarte. Cada linha considera custo incremental de infraestrutura de R$ 0. Os impactos são qualitativos. P1 indica prioridade alta e P2 melhoria secundária.

| Referência e função | Lacuna e mudança no LineVoz | CPU, rede e bateria | Firestore / Worker | Plataforma e decisão |
|---|---|---|---|---|
| Discord, escolha de tela e estado de voz | Antes foco escondia tudo. Grade com miniaturas, escolha local, quadros recebidos e controle de qualidade por canal de dados | Menos bits nas miniaturas, vários decodificadores ainda ativos | 0 / 0 por seleção | Web e APK, B P1 |
| TeamSpeak, volume por cliente | Antes apenas mic local. Ganho e mudo por UID sem alterar outros ouvintes | Baixo / estável / baixo | 0 / 0 | Ambos, A P1 |
| Mumble, detecção de voz, eco e pressão para falar | Mantidos indicadores de nível, pedidos de supressão de ruído e eco, modo manual opcional. Sem bloqueio automático agressivo de voz | DSP do dispositivo, possível custo adicional | 0 / 0 | Ambos, B P1 |
| Steam Voice, captura durante jogos | Serviço em primeiro plano e retorno pela notificação, sem sobreposição no jogo | Capturar e codificar aumenta temperatura e consumo | 0 / 0 adicional | APK, B P1. Navegador depende do SO |
| Guilded, organização de equipes | Manter uma única sala privada, sem comunidades públicas | Evita trabalho extra | 0 / 0 | Ambos, C P2 |
| Meet, organização e foco | Troca local sem recriar pares, mosaico e ajuste de proporção. Não integrar a API descontinuada | Layout local e redução de pixels | 0 / 0 | Ambos, B P1 |
| Zoom, gravação e compatibilidade web | Fonte selecionável, arquivo local e tratamento de indisponibilidade. Sem gravação em nuvem | Encoder, memória e armazenamento local aumentam | 0 / 0 | Ambos, B P2 |
| Teams, controles de participantes | Painel recuperável, separação entre mudo local e expulsão administrativa | Baixo / consulta sob demanda / baixo | Depende do backend / por ação | Ambos, A P1 |
| Amostras WebRTC, recuperação de ICE | Antes sem reinício automático, agora reoferta ordenada e espera crescente para falhas de consulta | Picos na renegociação | Depende do backend / sinais extras | Ambos, B P1 |
| SFU, TURN pago, armazenamento remoto e métricas externas | Fora do orçamento. Mantida malha P2P com STUN | Sem retransmissor, NAT restritivo pode impedir mídia | Sem novo serviço | Ambos, C |

O canal de dados envia somente uma preferência de qualidade. Uma miniatura pede até 240p, 10 fps e 300 kbit/s. Em salas com quatro ou mais pares por dispositivo, o alvo geral é limitado a 720p e 30 fps, com orçamento de envio dividido. Em 1:1 permanecem opções maiores dependentes do hardware. Não há garantia de 4K ou 60 fps. O foco não suspende os outros vídeos, o que permite troca rápida e mantém custo de decodificação. A gravação e a suspensão de abas dependem do sistema. Não foi medido FPS de Free Fire, calor, bateria, inteligibilidade da voz ou rotação física.

## Fontes e limites da pesquisa

Consultei os seguintes repositórios e documentação pública. São referências de engenharia, não evidência de testes nos produtos. Nenhum SDK concorrente foi incorporado.

- [Discord, voz e retomada](https://github.com/discord/discord-api-docs/blob/main/developers/topics/voice-connections.mdx), [TeamSpeak, controle por cliente](https://github.com/TeamSpeak-Systems/ts3client-pluginsdk/blob/master/include/ts3_functions.h), [Mumble, áudio e VAD](https://github.com/mumble-voip/mumble/blob/master/src/mumble/AudioInput.cpp), [Steam, interface de voz](https://github.com/ValveSoftware/source-sdk-2013/blob/master/src/public/steam/isteamuser.h).
- [Guilded.js arquivado, referência comunitária](https://github.com/GuildedJS/Guilded.js), [Meet Media API, aviso de descontinuação](https://github.com/googleworkspace/meet-media-api-samples), [Zoom Meeting SDK](https://github.com/zoom/meetingsdk-web-sample), [Microsoft Graph, chamadas](https://github.com/microsoftgraph/microsoft-graph-docs-contrib/blob/main/api-reference/v1.0/resources/call.md).
- [Reinício ICE](https://github.com/webrtc/samples/blob/gh-pages/src/content/peerconnection/restart-ice/js/main.js). Mumble e as amostras WebRTC têm licenças permissivas com condições de atribuição. Apenas consulta. O teste isolado usa @roamhq/wrtc 0.10.0, BSD-2-Clause, fora da aplicação. Não houve auditoria independente de binários ou vulnerabilidades.
- [Workers Free](https://github.com/cloudflare/cloudflare-docs/blob/production/src/content/docs/workers/platform/limits.mdx), [Actions](https://github.com/github/docs/blob/main/content/billing/concepts/product-billing/github-actions.md) e [franquias](https://github.com/github/docs/blob/main/content/billing/reference/product-usage-included.md). O workflow usa Ubuntu padrão. A documentação distingue repositórios públicos e privados. O plano Free individual lista 500 MB e US$ 12 de computação incluída para consumo cobrado. O saldo da conta não está disponível.
- Acesso bloqueado às páginas de [Firestore](https://firebase.google.com/docs/firestore/quotas), [Authentication](https://firebase.google.com/docs/auth/limits) e [Spark](https://firebase.google.com/pricing). As páginas comerciais de ajuda também não estavam disponíveis. As interfaces de voz consultadas não documentam todos os detalhes visuais de cada produto.
