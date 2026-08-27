# Relatorio - Contract Net Protocol via UDP

## Visao geral

O sistema possui um processo Gerente e tres processos Agente, comunicando-se
somente por UDP (`DatagramSocket` e `DatagramPacket`). O Gerente conhece de
antemao os agentes em `127.0.0.1:9001`, `:9002` e `:9003` e publica quatro
tarefas de fatorial. O Gerente inicia os tres agentes locais automaticamente,
todos com carga inicial 1. As tarefas 1 e 2 sao rejeitadas pelo gerente apos a
fase de propostas; as tarefas 3 e 4 sao adjudicadas ao melhor agente. Apos
concluir uma tarefa, a carga do agente vencedor aumenta em uma unidade.

As quatro fases do CNP sao: (1) o Gerente envia um CFP a todos; (2) os agentes
respondem com propostas; (3) o Gerente envia ADJUDICACAO ao vencedor e REJEICAO
aos demais; (4) o vencedor calcula e devolve RESULTADO. Todos os textos usam
UTF-8 e campos separados por ponto e virgula.

## Protocolo de mensagens

| Mensagem | Formato | Exemplo |
|---|---|---|
| Chamada | `CFP;id;tipo;parametro` | `CFP;3;FATORIAL;30` |
| Proposta | `PROPOSTA;id;porta;custo;carga` | `PROPOSTA;3;9002;60;2` |
| Adjudicacao | `ADJUDICACAO;id;tipo;parametro` | `ADJUDICACAO;3;FATORIAL;30` |
| Rejeicao | `REJEICAO;id` | `REJEICAO;3` |
| Resultado | `RESULTADO;id;porta;valor;duracaoMs` | `RESULTADO;3;9002;265252859812191058636308480000000;0` |

O custo e `cargaAtual * parametroDaTarefa`. Ganha o menor custo. Em empate,
ganha o agente com a menor porta UDP, tornando a decisao deterministica. O
Gerente aceita no maximo uma proposta por agente conhecido e confere ID, IP e
porta do remetente.

O prazo de propostas e uma janela total de 3 segundos implementada com
`setSoTimeout`; pacotes recebidos nao reiniciam esse prazo. Assim, um agente
ausente e apenas desconsiderado. A espera pelo resultado tambem e limitada, em
10 segundos, para impedir bloqueio indefinido.

## Evidencia de execucao

O trecho abaixo deve ser substituido ou complementado por uma captura de tela
da execucao na apresentacao. Ele foi obtido executando o Gerente:

```text
[GERENTE][T1] Tarefa rejeitada pela politica do gerente.
[GERENTE][T1][AGENTE 9001] REJEICAO enviada.
[GERENTE][T1][AGENTE 9002] REJEICAO enviada.
[GERENTE][T1][AGENTE 9003] REJEICAO enviada.
[GERENTE][T2] Tarefa rejeitada pela politica do gerente.
[GERENTE][T2][AGENTE 9001] REJEICAO enviada.
[GERENTE][T2][AGENTE 9002] REJEICAO enviada.
[GERENTE][T2][AGENTE 9003] REJEICAO enviada.
[GERENTE][T3] Vencedor: agente 9001 (custo=30, carga=1).
[GERENTE][T3][AGENTE 9001] RESULTADO: valor=265252859812191058636308480000000, duracao=0 ms.
[GERENTE][T4] Vencedor: agente 9002 (custo=35, carga=1).
[GERENTE][T4][AGENTE 9002] RESULTADO: valor=10333147966386144929666651337523200000000, duracao=0 ms.
[GERENTE] Todas as tarefas foram avaliadas.
```

Com cargas iniciais iguais, as tarefas 1 e 2 demonstram a rejeicao das propostas
sem execucao. Na tarefa 3, o desempate entrega a adjudicacao ao agente 9001.
Sua carga sobe para 2; na tarefa 4, os agentes 9002 e 9003 passam a oferecer
custos menores, e o empate entre eles e vencido pela menor porta.
