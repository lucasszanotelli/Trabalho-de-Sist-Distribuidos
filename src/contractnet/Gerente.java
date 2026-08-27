package contractnet;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Gerente {
    private static final int PORTA_GERENTE = 8999;
    private static final int TIMEOUT_PROPOSTAS_MS = 3000;
    private static final int TIMEOUT_RESULTADO_MS = 10000;
    private static final int TEMPO_INICIALIZACAO_AGENTES_MS = 500;
    private static final int TEMPO_APOS_DECISOES_MS = 100;
    private static final int PRIMEIRA_TAREFA_ACEITA = 3;

    private final List<InetSocketAddress> agentes;
    private final List<Tarefa> tarefas;

    public Gerente() throws IOException {
        InetAddress localhost = InetAddress.getByName("127.0.0.1");
        agentes = Arrays.asList(
                new InetSocketAddress(localhost, 9001),
                new InetSocketAddress(localhost, 9002),
                new InetSocketAddress(localhost, 9003));
        tarefas = Arrays.asList(
                new Tarefa(1, "FATORIAL", 20),
                new Tarefa(2, "FATORIAL", 25),
                new Tarefa(3, "FATORIAL", 30),
                new Tarefa(4, "FATORIAL", 35));
    }

    public static void main(String[] args) {
        try {
            new Gerente().executar();
        } catch (IOException ex) {
            System.err.println("[GERENTE] Falha de rede: " + ex.getMessage());
        }
    }

    public void executar() throws IOException {
        iniciarAgentesLocais();
        try (DatagramSocket socket = new DatagramSocket(PORTA_GERENTE)) {
            System.out.println();
            System.out.println("============================================================");
            System.out.printf("[GERENTE] Porta %d | Agentes conhecidos: %d | Tarefas: %d%n",
                    PORTA_GERENTE, agentes.size(), tarefas.size());
            System.out.printf("[GERENTE] Politica: tarefas 1 e 2 rejeitadas; tarefas %d e 4 aceitas.%n",
                    PRIMEIRA_TAREFA_ACEITA);
            System.out.println("============================================================");
            System.out.printf("[GERENTE] Iniciado na porta %d com %d agentes conhecidos.%n",
                    PORTA_GERENTE, agentes.size());
            for (Tarefa tarefa : tarefas) {
                processarTarefa(socket, tarefa);
            }
            System.out.println();
            System.out.println("============================================================");
            System.out.println("[GERENTE] Todas as tarefas foram avaliadas.");
            System.out.println("============================================================");
        }
    }

    private void iniciarAgentesLocais() {
        for (InetSocketAddress agente : agentes) {
            Thread thread = new Thread(() -> new Agente(agente.getPort(), 1).executar(),
                    "agente-" + agente.getPort());
            thread.setDaemon(true);
            thread.start();
        }

        pausar(TEMPO_INICIALIZACAO_AGENTES_MS);
    }

    private void processarTarefa(DatagramSocket socket, Tarefa tarefa) throws IOException {
        imprimirCabecalhoTarefa(tarefa);
        enviarCfp(socket, tarefa);
        List<Proposta> propostas = receberPropostas(socket, tarefa.getId());

        if (propostas.isEmpty()) {
            System.out.printf("[GERENTE][T%d] Nenhuma proposta recebida; tarefa ignorada.%n",
                    tarefa.getId());
            return;
        }

        if (!tarefaAceita(tarefa)) {
            rejeitarTodasAsPropostas(socket, tarefa, propostas);
            return;
        }

        // Desempate deterministico: vence a proposta da porta UDP numericamente menor.
        Proposta vencedora = propostas.stream()
                .min(Comparator.comparingLong(Proposta::getCusto)
                        .thenComparingInt(p -> p.getEndereco().getPort()))
                .get();

        System.out.printf("[GERENTE][T%d] Vencedor: agente %d (custo=%d, carga=%d).%n",
                tarefa.getId(), vencedora.getEndereco().getPort(), vencedora.getCusto(),
                vencedora.getCarga());
        comunicarDecisao(socket, tarefa, propostas, vencedora);
        aguardarResultado(socket, tarefa.getId(), vencedora.getEndereco());
    }

    private static void imprimirCabecalhoTarefa(Tarefa tarefa) {
        System.out.println();
        System.out.println("------------------------------------------------------------");
        System.out.printf("[GERENTE][T%d] %s(%d) | %s%n",
                tarefa.getId(), tarefa.getTipo(), tarefa.getParametro(),
                tarefaAceita(tarefa) ? "ACEITAR MELHOR PROPOSTA" : "REJEITAR TAREFA");
        System.out.println("------------------------------------------------------------");
    }

    private static boolean tarefaAceita(Tarefa tarefa) {
        return tarefa.getId() >= PRIMEIRA_TAREFA_ACEITA;
    }

    private void enviarCfp(DatagramSocket socket, Tarefa tarefa) throws IOException {
        String mensagem = Protocolo.cfp(tarefa);
        for (InetSocketAddress agente : agentes) {
            enviar(socket, mensagem, agente);
            System.out.printf("[GERENTE][T%d][AGENTE %d] CFP enviado -> %s%n",
                    tarefa.getId(), agente.getPort(), mensagem);
        }
    }

    private List<Proposta> receberPropostas(DatagramSocket socket, int tarefaId) throws IOException {
        Map<Integer, Proposta> porPorta = new HashMap<>();
        long limite = System.currentTimeMillis() + TIMEOUT_PROPOSTAS_MS;

        // O prazo e global para a fase, por isso e recalculado a cada recepcao.
        while (porPorta.size() < agentes.size()) {
            long restante = limite - System.currentTimeMillis();
            if (restante <= 0) {
                break;
            }
            socket.setSoTimeout((int) restante);
            DatagramPacket pacote = novoPacote();
            try {
                socket.receive(pacote);
                String mensagem = Protocolo.decodificar(pacote.getData(), pacote.getLength());
                Proposta proposta = analisarProposta(mensagem, pacote, tarefaId);
                if (proposta != null && !porPorta.containsKey(proposta.getEndereco().getPort())) {
                    porPorta.put(proposta.getEndereco().getPort(), proposta);
                    System.out.printf("[GERENTE][T%d][AGENTE %d] Proposta recebida: custo=%d, carga=%d.%n",
                            tarefaId, proposta.getEndereco().getPort(), proposta.getCusto(),
                            proposta.getCarga());
                }
            } catch (SocketTimeoutException ex) {
                break;
            }
        }

        if (porPorta.size() < agentes.size()) {
            System.out.printf("[GERENTE][T%d] Timeout de propostas: %d de %d agentes responderam.%n",
                    tarefaId, porPorta.size(), agentes.size());
        }
        List<Proposta> propostas = new ArrayList<>(porPorta.values());
        propostas.sort(Comparator.comparingInt(p -> p.getEndereco().getPort()));
        return propostas;
    }

    private Proposta analisarProposta(String mensagem, DatagramPacket pacote, int tarefaId) {
        try {
            String[] c = Protocolo.campos(mensagem);
            if (c.length != 5 || !"PROPOSTA".equals(c[0]) || Integer.parseInt(c[1]) != tarefaId) {
                return null;
            }
            int portaDeclarada = Integer.parseInt(c[2]);
            InetSocketAddress origem = new InetSocketAddress(pacote.getAddress(), pacote.getPort());
            if (portaDeclarada != pacote.getPort() || !agentes.contains(origem)) {
                System.out.println("[GERENTE] Proposta ignorada: remetente nao reconhecido.");
                return null;
            }
            return new Proposta(origem, Long.parseLong(c[3]), Integer.parseInt(c[4]));
        } catch (NumberFormatException ex) {
            System.out.println("[GERENTE] Proposta malformada ignorada: " + mensagem);
            return null;
        }
    }

    private void rejeitarTodasAsPropostas(DatagramSocket socket, Tarefa tarefa,
            List<Proposta> propostas) throws IOException {
        System.out.printf("[GERENTE][T%d] Tarefa rejeitada pela politica do gerente.%n",
                tarefa.getId());
        for (Proposta proposta : propostas) {
            enviar(socket, Protocolo.rejeicao(tarefa.getId()), proposta.getEndereco());
            System.out.printf("[GERENTE][T%d][AGENTE %d] REJEICAO enviada.%n",
                    tarefa.getId(), proposta.getEndereco().getPort());
        }
        pausar(TEMPO_APOS_DECISOES_MS);
    }

    private void comunicarDecisao(DatagramSocket socket, Tarefa tarefa,
            List<Proposta> propostas, Proposta vencedora) throws IOException {
        for (Proposta proposta : propostas) {
            boolean venceu = proposta.getEndereco().equals(vencedora.getEndereco());
            String mensagem = venceu ? Protocolo.adjudicacao(tarefa)
                    : Protocolo.rejeicao(tarefa.getId());
            enviar(socket, mensagem, proposta.getEndereco());
            System.out.printf("[GERENTE][T%d][AGENTE %d] %s enviada.%n",
                    tarefa.getId(), proposta.getEndereco().getPort(),
                    venceu ? "ADJUDICACAO" : "REJEICAO");
        }
        pausar(TEMPO_APOS_DECISOES_MS);
    }

    private void aguardarResultado(DatagramSocket socket, int tarefaId,
            InetSocketAddress vencedor) throws IOException {
        long limite = System.currentTimeMillis() + TIMEOUT_RESULTADO_MS;
        while (true) {
            long restante = limite - System.currentTimeMillis();
            if (restante <= 0) {
                System.out.printf("[GERENTE][T%d] Timeout aguardando resultado.%n", tarefaId);
                return;
            }
            socket.setSoTimeout((int) restante);
            DatagramPacket pacote = novoPacote();
            try {
                socket.receive(pacote);
                String mensagem = Protocolo.decodificar(pacote.getData(), pacote.getLength());
                String[] c = Protocolo.campos(mensagem);
                if (c.length == 5 && "RESULTADO".equals(c[0])
                        && Integer.parseInt(c[1]) == tarefaId
                        && Integer.parseInt(c[2]) == vencedor.getPort()
                        && pacote.getPort() == vencedor.getPort()
                        && pacote.getAddress().equals(vencedor.getAddress())) {
                    System.out.printf("[GERENTE][T%d][AGENTE %s] RESULTADO: valor=%s, duracao=%s ms.%n",
                            tarefaId, c[2], c[3], c[4]);
                    return;
                }
            } catch (SocketTimeoutException ex) {
                System.out.printf("[GERENTE][T%d] Timeout aguardando resultado.%n", tarefaId);
                return;
            } catch (NumberFormatException ex) {
                System.out.println("[GERENTE] Resultado malformado ignorado.");
            }
        }
    }

    private static DatagramPacket novoPacote() {
        byte[] buffer = new byte[Protocolo.TAMANHO_BUFFER];
        return new DatagramPacket(buffer, buffer.length);
    }

    private static void enviar(DatagramSocket socket, String mensagem,
            InetSocketAddress destino) throws IOException {
        byte[] dados = Protocolo.codificar(mensagem);
        socket.send(new DatagramPacket(dados, dados.length, destino));
    }

    private static void pausar(int milissegundos) {
        try {
            Thread.sleep(milissegundos);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class Proposta {
        private final InetSocketAddress endereco;
        private final long custo;
        private final int carga;

        private Proposta(InetSocketAddress endereco, long custo, int carga) {
            this.endereco = endereco;
            this.custo = custo;
            this.carga = carga;
        }

        private InetSocketAddress getEndereco() {
            return endereco;
        }

        private long getCusto() {
            return custo;
        }

        private int getCarga() {
            return carga;
        }
    }
}
