# LineVoz • auditoria da versão 1.1.0

Base c550265, branch main. O APK incorpora o identificador da revisão na versão. A entrega é de depuração. A implantação do Worker, a homologação em celulares e a validação com contas reais permanecem pendentes.

## O que os testes permitem afirmar

A nota cobre sete verificações locais de regressão com pesos iguais. Antes, 5/7 ou **7,1/10**. Depois, 7/7 ou **10/10**. Esta escala não mede prontidão para produção. Executei os três testes web da respectiva versão e os mesmos quatro testes das funções nas duas versões. A versão anterior recusava o segundo compartilhamento e rejeitava o formato de PIN antes de verificar tentativas.

| Ensaio | Resultado | Alcance |
|---|---|---|
| Node e funções | 7/7 | Permissões tardias de microfone e tela, erro HTTP sem JSON, rejeição anônima nas 11 funções, seis operações privilegiadas negadas, oito compartilhamentos com parada isolada, PIN errado e bloqueio após cinco erros. Banco em memória. |
| Mídia nativa | 2, 4, 6 e 8 participantes | 2, 12, 30 e 56 direções respectivamente, cada uma com vídeo decodificado e áudio. Mídia sintética de 160×90 a 5 fps e amostras a 48 kHz. Entrada progressiva com telas ativas. |
| Controle P2P | Passou | Pedido de miniatura por destinatário, reinício de ICE, parada de um vídeo com continuidade da voz e outro vídeo. Não simula mudança de operadora. |
| Desempenho | 10,47 s de parede, 11,35 s de CPU, pico de 365.980 KiB de RSS | Um processo Node com todos os pares na mesma máquina Linux. Inclui inicialização. Não extrapolar para aparelhos, jogos ou três horas. |
| Chromium com API simulada | Passou | PIN incorreto, apagar e redigitar, botão ADM antes e depois, ocultação para outros perfis, mudo, espaço para falar, seleção independente e miniaturas em 2/4/6/8 páginas, saída de tela cheia, gravação e parada local. WebM VP8 decodificado com ffprobe. |
| Chromium com ICE real | Falhou | Oferta e resposta sem candidatos. A política do navegador desativa UDP sem proxy. O teste nativo separado usa o código de negociação web com libwebrtc e sinalização em memória. |
| Android | Compilação de depuração aprovada | Sem aparelho ADB, sem KVM. Não houve instalação, validação física ou teste APK contra navegador. Há avisos de APIs descontinuadas de login Google e Compose. |

## Inventário e diagnóstico

- **Web** — index.html reunia UI, sala, mídia e controle de conta. O foco ocultava outros vídeos. O estado remoto dependia do campo sharing e de uma próxima consulta. Agora o UID vem da conexão, a grade exige crescimento de framesDecoded e a seleção não interrompe o áudio. A gravação antes exigia a própria captura. Agora usa a fonte selecionada e o áudio disponível dessa fonte. O navegador escolhe o formato. A gravação em memória mantém a proteção de aproximadamente 150 MiB.
- **Android** — Rtc.kt não explicitava SEND_RECV na resposta. O acesso repetido a transceivers podia invalidar referências Java. Foram adicionados cache por conexão, leitura de quadros, proteção contra eventos antigos, reoferta do iniciador, ajuste de captura na rotação e controle de qualidade. Não foi possível isolar uma causa única no aparelho. LiveService preserva a voz e verifica a sessão da autorização de captura. MainActivity mantém a grade, o foco, o cinema e os controles inferiores. Clip.kt grava o vídeo selecionado localmente com MediaCodec e MediaMuxer. O MP4 não inclui áudio.
- **Conta e PIN** — o botão ADM ficava no bloco que desaparecia após três segundos. Uma falha em ownerStatus deixava o usuário sem nova tentativa. O botão saiu desse bloco, há nova consulta e leitura do papel retornado pelo servidor. RoomPin não dispara uma segunda limpeza que apagava o erro. Api.kt captura a sessão antes do token e limita a espera. AdminPanel mantém PIN, autorização, revogação, expulsão, lista, bloqueio e encerramento. Não foram executadas mutações reais de usuários.
- **Servidor** — os dois clientes usam o Worker. O repositório contém também uma implementação Firebase diferente, com sid em vez de session e sem os endpoints listPlayers, revokePlayer, heartbeat, roomState, signal e ackSignals. O bloqueio global sharerUid foi comprovado nessa implementação, não no Worker. O código Firebase agora usa o conjunto de UIDs da sessão e o estado individual, aceita quatro dígitos e mantém senhas antigas de 8 a 128 caracteres. PIN curto exige a conta autorizada e preserva o bloqueio por conta. O servidor verifica a propriedade, inclusive na inicialização. Sem publicação ou migração.
- **Segurança** — regras Firestore restringem membros, destino, tamanho e campos de sinalização. Não equivalem a validação do Worker com privilégios de servidor. Confirmar ali o JWT, a origem do UID, o vínculo do remetente e destinatário à mesma sessão, a expiração, a deduplicação, o limite de oito, autorização ADM e tentativas. Impedir leitura cruzada de sinais. Não enviar tokens em relatórios. O .env já rastreado deve permanecer fora da raiz pública. Não alterei OAuth, certificados registrados, contas ou dados. As requisições ao módulo Firebase e à API receberam 403 do proxy antes de alcançar o serviço.
- **Empacotamento** — a raiz contém settings.gradle.kts e gradle.propeties históricos. O projeto válido é linevoz-android. O manifesto já declara microfone, projeção e serviço em primeiro plano. Gradle e Actions passaram a identificar o APK pela revisão, com validação antes de publicar o artefato. Nenhuma dependência adicionada ao app. As dependências de teste ficam fora do projeto. O APK de Actions pode ter certificado de depuração distinto do local.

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

## Fontes e limites da pesquisa

Consultei os seguintes repositórios e documentação pública. São referências de engenharia, não evidência de testes nos produtos. Nenhum SDK concorrente foi incorporado.

- [Discord, voz e retomada](https://github.com/discord/discord-api-docs/blob/main/developers/topics/voice-connections.mdx), [TeamSpeak, controle por cliente](https://github.com/TeamSpeak-Systems/ts3client-pluginsdk/blob/master/include/ts3_functions.h), [Mumble, áudio e VAD](https://github.com/mumble-voip/mumble/blob/master/src/mumble/AudioInput.cpp), [Steam, interface de voz](https://github.com/ValveSoftware/source-sdk-2013/blob/master/src/public/steam/isteamuser.h).
- [Guilded.js arquivado, referência comunitária](https://github.com/GuildedJS/Guilded.js), [Meet Media API, aviso de descontinuação](https://github.com/googleworkspace/meet-media-api-samples), [Zoom Meeting SDK](https://github.com/zoom/meetingsdk-web-sample), [Microsoft Graph, chamadas](https://github.com/microsoftgraph/microsoft-graph-docs-contrib/blob/main/api-reference/v1.0/resources/call.md).
- [Reinício ICE](https://github.com/webrtc/samples/blob/gh-pages/src/content/peerconnection/restart-ice/js/main.js). Mumble e as amostras WebRTC têm licenças permissivas com condições de atribuição. Apenas consulta. O teste isolado usa @roamhq/wrtc 0.10.0, BSD-2-Clause, fora da aplicação. Não houve auditoria independente de binários ou vulnerabilidades.
- [Workers Free](https://github.com/cloudflare/cloudflare-docs/blob/production/src/content/docs/workers/platform/limits.mdx), [Actions](https://github.com/github/docs/blob/main/content/billing/concepts/product-billing/github-actions.md) e [franquias](https://github.com/github/docs/blob/main/content/billing/reference/product-usage-included.md). O workflow usa Ubuntu padrão. A documentação distingue repositórios públicos e privados. O plano Free individual lista 500 MB e US$ 12 de computação incluída para consumo cobrado. O saldo da conta não está disponível.
- Acesso bloqueado às páginas de [Firestore](https://firebase.google.com/docs/firestore/quotas), [Authentication](https://firebase.google.com/docs/auth/limits) e [Spark](https://firebase.google.com/pricing). As páginas comerciais de ajuda também não estavam disponíveis. As interfaces de voz consultadas não documentam todos os detalhes visuais de cada produto.

## Homologação pendente

1. Comparar a revisão no APK e validar a impressão digital do certificado com o responsável pelo OAuth. Não apagar a instalação existente.
2. Usar contas de teste do proprietário e de jogador, verificar o PIN e nova tentativa, direitos por sessão e efeitos de todas as ações ADM no servidor de homologação.
3. Conectar APK e navegador em redes diferentes, testar ingresso tardio, captura em segundo plano, rotação, chamada de três horas, mudança de Wi-Fi para dados móveis, suspensão e retomada. Medir quadros, voz, perda e RTT por UID. Reproduzir o MP4 em aparelho.
4. Obter o código do Worker e contadores oficiais antes de afirmar compatibilidade ou margem de cotas. Nenhum deploy automático do backend faz parte desta revisão.
