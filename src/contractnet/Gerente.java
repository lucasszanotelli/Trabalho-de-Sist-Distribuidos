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
                new Tarefa(4, "FATORIAL", 35),
                new Tarefa(5, "FATORIAL", 40));
    }

    public static void main(String[] args) {
        try {
            new Gerente().executar();
        } catch (IOException ex) {
            System.err.println("[GERENTE] Falha de rede: " + ex.getMessage());
        }
    }

    public void executar() throws IOException {
        try (DatagramSocket socket = new DatagramSocket(PORTA_GERENTE)) {
            System.out.printf("[GERENTE] Iniciado na porta %d com %d agentes conhecidos.%n",
                    PORTA_GERENTE, agentes.size());
            for (Tarefa tarefa : tarefas) {
                processarTarefa(socket, tarefa);
            }
            System.out.println("[GERENTE] Todas as tarefas foram processadas.");
        }
    }

    private void processarTarefa(DatagramSocket socket, Tarefa tarefa) throws IOException {
        System.out.println("\n[GERENTE] === Iniciando " + tarefa + " ===");
        enviarCfp(socket, tarefa);
        List<Proposta> propostas = receberPropostas(socket, tarefa.getId());

        if (propostas.isEmpty()) {
            System.out.printf("[GERENTE] Nenhuma proposta para a tarefa %d; tarefa ignorada.%n",
                    tarefa.getId());
            return;
        }

        // Desempate deterministico: vence a proposta da porta UDP numericamente menor.
        Proposta vencedora = propostas.stream()
                .min(Comparator.comparingLong(Proposta::getCusto)
                        .thenComparingInt(p -> p.getEndereco().getPort()))
                .get();

        System.out.printf("[GERENTE] Vencedor da tarefa %d: agente %d (custo=%d, carga=%d).%n",
                tarefa.getId(), vencedora.getEndereco().getPort(), vencedora.getCusto(),
                vencedora.getCarga());
        comunicarDecisao(socket, tarefa, propostas, vencedora);
        aguardarResultado(socket, tarefa.getId(), vencedora.getEndereco());
    }

    private void enviarCfp(DatagramSocket socket, Tarefa tarefa) throws IOException {
        String mensagem = Protocolo.cfp(tarefa);
        for (InetSocketAddress agente : agentes) {
            enviar(socket, mensagem, agente);
            System.out.printf("[GERENTE] CFP enviado a %s:%d -> %s%n",
                    agente.getAddress().getHostAddress(), agente.getPort(), mensagem);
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
                    System.out.printf("[GERENTE] Proposta recebida do agente %d: custo=%d, carga=%d.%n",
                            proposta.getEndereco().getPort(), proposta.getCusto(), proposta.getCarga());
                }
            } catch (SocketTimeoutException ex) {
                break;
            }
        }

        if (porPorta.size() < agentes.size()) {
            System.out.printf("[GERENTE] Timeout de propostas: %d de %d agentes responderam.%n",
                    porPorta.size(), agentes.size());
        }
        return new ArrayList<>(porPorta.values());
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

    private void comunicarDecisao(DatagramSocket socket, Tarefa tarefa,
            List<Proposta> propostas, Proposta vencedora) throws IOException {
        for (Proposta proposta : propostas) {
            boolean venceu = proposta.getEndereco().equals(vencedora.getEndereco());
            String mensagem = venceu ? Protocolo.adjudicacao(tarefa)
                    : Protocolo.rejeicao(tarefa.getId());
            enviar(socket, mensagem, proposta.getEndereco());
            System.out.printf("[GERENTE] %s enviado ao agente %d.%n",
                    venceu ? "ADJUDICACAO" : "REJEICAO", proposta.getEndereco().getPort());
        }
    }

    private void aguardarResultado(DatagramSocket socket, int tarefaId,
            InetSocketAddress vencedor) throws IOException {
        long limite = System.currentTimeMillis() + TIMEOUT_RESULTADO_MS;
        while (true) {
            long restante = limite - System.currentTimeMillis();
            if (restante <= 0) {
                System.out.printf("[GERENTE] Timeout aguardando resultado da tarefa %d.%n", tarefaId);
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
                    System.out.printf("[GERENTE] RESULTADO tarefa %d, agente %s: valor=%s, duracao=%s ms.%n",
                            tarefaId, c[2], c[3], c[4]);
                    return;
                }
            } catch (SocketTimeoutException ex) {
                System.out.printf("[GERENTE] Timeout aguardando resultado da tarefa %d.%n", tarefaId);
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
