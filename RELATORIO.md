# Relatorio - Contract Net Protocol via UDP

## Visao geral

O sistema possui um processo Gerente e tres processos Agente, comunicando-se
somente por UDP (`DatagramSocket` e `DatagramPacket`). O Gerente conhece de
antemao os agentes em `127.0.0.1:9001`, `:9002` e `:9003` e publica cinco
tarefas de fatorial. Cada agente inicia com uma carga configuravel na linha de
comando. Apos concluir uma tarefa, sua carga aumenta em uma unidade.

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
dos quatro terminais na apresentacao. Ele foi obtido iniciando os tres agentes
com carga 1 e depois o Gerente:

```text
[GERENTE] Vencedor da tarefa 1: agente 9001 (custo=20, carga=1).
[GERENTE] RESULTADO tarefa 1, agente 9001: valor=2432902008176640000, duracao=1 ms.
[GERENTE] Vencedor da tarefa 2: agente 9002 (custo=25, carga=1).
[GERENTE] RESULTADO tarefa 2, agente 9002: valor=15511210043330985984000000, duracao=1 ms.
[GERENTE] Vencedor da tarefa 3: agente 9003 (custo=30, carga=1).
[GERENTE] RESULTADO tarefa 3, agente 9003: valor=265252859812191058636308480000000, duracao=1 ms.
[GERENTE] Vencedor da tarefa 4: agente 9001 (custo=70, carga=2).
[GERENTE] RESULTADO tarefa 4, agente 9001: valor=10333147966386144929666651337523200000000, duracao=0 ms.
[GERENTE] Vencedor da tarefa 5: agente 9002 (custo=80, carga=2).
[GERENTE] RESULTADO tarefa 5, agente 9002: valor=815915283247897734345611269596115894272000000000, duracao=0 ms.
[GERENTE] Todas as tarefas foram processadas.
```

Com cargas iniciais iguais, o desempate entrega a primeira tarefa ao agente
9001. Sua carga sobe para 2; os agentes 9002 e 9003 passam a oferecer custos
menores. Nas rodadas seguintes, a carga acumulada alterna os vencedores,
evidenciando o balanceamento dinamico.
