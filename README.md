# Contract Net Protocol via UDP

Projeto Java/NetBeans que demonstra um gerente distribuindo cinco calculos de
fatorial entre tres agentes independentes pelo Contract Net Protocol (CNP).

## Execucao no terminal

Compile com `ant clean jar` (ou `javac -d build/classes src/contractnet/*.java`).
Abra quatro terminais na pasta do projeto e execute, nesta ordem:

```text
java -cp build/classes contractnet.Agente 9001 1
java -cp build/classes contractnet.Agente 9002 1
java -cp build/classes contractnet.Agente 9003 1
java -cp build/classes contractnet.Gerente
```

No NetBeans, abra a pasta como projeto. Execute cada agente separadamente,
informando os argumentos `9001 1`, `9002 1` e `9003 1`; depois execute
`contractnet.Gerente`. O gerente usa a porta 8999.

Veja `RELATORIO.md` para a especificacao do protocolo e uma evidencia completa.
