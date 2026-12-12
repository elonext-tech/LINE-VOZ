# Testes e homologação do LineVoz 1.1.0

[Auditoria](AUDITORIA.md) · [Comparação](BENCHMARK.md) · [Testes](TESTES.md) · [Consumo](CONSUMO_FIREBASE.md)

Resultados referentes ao [commit 156f3cb](https://github.com/oanalistapro/MEU-PDF/commit/156f3cb4e6c1df7aa1aad7a07925021d067c0163).

Os [comandos de teste e compilação](../README.md) partem da raiz do projeto. Registre a revisão e o ambiente em cada nova execução.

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

## Homologação pendente

1. Comparar a revisão no APK e validar a impressão digital do certificado com o responsável pelo OAuth. Não apagar a instalação existente.
2. Usar contas de teste do proprietário e de jogador, verificar o PIN e nova tentativa, direitos por sessão e efeitos de todas as ações ADM no servidor de homologação.
3. Conectar APK e navegador em redes diferentes, testar ingresso tardio, captura em segundo plano, rotação, chamada de três horas, mudança de Wi-Fi para dados móveis, suspensão e retomada. Medir quadros, voz, perda e RTT por UID. Reproduzir o MP4 em aparelho.
4. Obter o código do Worker e contadores oficiais antes de afirmar compatibilidade ou margem de cotas. Nenhum deploy automático do backend faz parte desta revisão.
