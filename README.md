# Contract Net Protocol via UDP

Projeto Java/NetBeans que demonstra um gerente avaliando quatro calculos de
fatorial entre tres agentes locais pelo Contract Net Protocol (CNP).
As tarefas 1 e 2 sao rejeitadas pelo gerente apos a fase de propostas; as
tarefas 3 e 4 sao adjudicadas ao melhor agente para exibir o resultado.

## Execucao no terminal

Compile com `ant clean jar` (ou `javac -d build/classes src/contractnet/*.java`).
Execute o gerente:

```text
java -cp build/classes contractnet.Gerente
```

No NetBeans, abra a pasta como projeto e execute `contractnet.Gerente`. O
gerente usa a porta 8999 e inicia os agentes locais nas portas 9001, 9002 e
9003 automaticamente.

Veja `RELATORIO.md` para a especificacao do protocolo e uma evidencia completa.
