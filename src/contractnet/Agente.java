package contractnet;

import java.io.IOException;
import java.math.BigInteger;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;

public class Agente {
    private final int porta;
    private int cargaAtual;
    private Integer tarefaPendente;
    private InetSocketAddress gerentePendente;

    public Agente(int porta, int cargaInicial) {
        this.porta = porta;
        this.cargaAtual = cargaInicial;
    }

    public static void main(String[] args) {
        if (args.length < 1 || args.length > 2) {
            System.err.println("Uso: java contractnet.Agente <porta> [carga-inicial]");
            return;
        }
        try {
            int porta = Integer.parseInt(args[0]);
            int carga = args.length == 2 ? Integer.parseInt(args[1]) : 1;
            if (porta < 1 || porta > 65535 || carga < 1) {
                throw new IllegalArgumentException("porta deve estar entre 1 e 65535 e carga deve ser positiva");
            }
            new Agente(porta, carga).executar();
        } catch (NumberFormatException ex) {
            System.err.println("[AGENTE] Porta e carga devem ser numeros inteiros.");
        } catch (IllegalArgumentException ex) {
            System.err.println("[AGENTE] Argumentos invalidos: " + ex.getMessage());
        }
    }

    public void executar() {
        try (DatagramSocket socket = new DatagramSocket(porta)) {
            System.out.printf("[AGENTE %d] Iniciado com carga=%d.%n", porta, cargaAtual);
            while (true) {
                DatagramPacket pacote = novoPacote();
                socket.receive(pacote);
                String mensagem = Protocolo.decodificar(pacote.getData(), pacote.getLength());
                processarMensagem(socket, pacote, mensagem);
            }
        } catch (SocketException ex) {
            System.err.printf("[AGENTE %d] Nao foi possivel abrir a porta: %s%n", porta, ex.getMessage());
        } catch (IOException ex) {
            System.err.printf("[AGENTE %d] Erro de rede: %s%n", porta, ex.getMessage());
        }
    }

    private void processarMensagem(DatagramSocket socket, DatagramPacket pacote,
            String mensagem) throws IOException {
        String[] c = Protocolo.campos(mensagem);
        try {
            switch (c[0]) {
                case "CFP":
                    tratarCfp(socket, pacote, c);
                    break;
                case "ADJUDICACAO":
                    tratarAdjudicacao(socket, pacote, c);
                    break;
                case "REJEICAO":
                    tratarRejeicao(pacote, c);
                    break;
                default:
                    System.out.printf("[AGENTE %d] Mensagem desconhecida ignorada: %s%n", porta, mensagem);
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException ex) {
            System.out.printf("[AGENTE %d] Mensagem malformada ignorada: %s%n", porta, mensagem);
        }
    }

    private void tratarCfp(DatagramSocket socket, DatagramPacket pacote, String[] c)
            throws IOException {
        if (c.length != 4 || !"FATORIAL".equals(c[2])) {
            return;
        }
        int tarefaId = Integer.parseInt(c[1]);
        int parametro = Integer.parseInt(c[3]);
        long custo = Math.multiplyExact((long) cargaAtual, parametro);
        tarefaPendente = tarefaId;
        gerentePendente = origem(pacote);
        String resposta = Protocolo.proposta(tarefaId, porta, custo, cargaAtual);
        enviar(socket, resposta, gerentePendente);
        System.out.printf("[AGENTE %d] CFP tarefa %d recebido; PROPOSTA custo=%d (carga=%d) enviada.%n",
                porta, tarefaId, custo, cargaAtual);
    }

    private void tratarAdjudicacao(DatagramSocket socket, DatagramPacket pacote, String[] c)
            throws IOException {
        if (c.length != 4 || !"FATORIAL".equals(c[2])) {
            return;
        }
        int tarefaId = Integer.parseInt(c[1]);
        int parametro = Integer.parseInt(c[3]);
        if (!Integer.valueOf(tarefaId).equals(tarefaPendente)
                || !origem(pacote).equals(gerentePendente)) {
            System.out.printf("[AGENTE %d] ADJUDICACAO inesperada ignorada para tarefa %d.%n", porta, tarefaId);
            return;
        }

        System.out.printf("[AGENTE %d] ADJUDICACAO recebida para tarefa %d; executando FATORIAL(%d).%n",
                porta, tarefaId, parametro);
        long inicio = System.nanoTime();
        BigInteger valor = fatorial(parametro);
        long duracaoMs = (System.nanoTime() - inicio) / 1_000_000;
        enviar(socket, Protocolo.resultado(tarefaId, porta, valor.toString(), duracaoMs), gerentePendente);
        cargaAtual++;
        tarefaPendente = null;
        gerentePendente = null;
        System.out.printf("[AGENTE %d] RESULTADO da tarefa %d enviado; nova carga=%d.%n",
                porta, tarefaId, cargaAtual);
    }

    private void tratarRejeicao(DatagramPacket pacote, String[] c) {
        if (c.length != 2) {
            return;
        }
        int tarefaId = Integer.parseInt(c[1]);
        if (Integer.valueOf(tarefaId).equals(tarefaPendente)
                && origem(pacote).equals(gerentePendente)) {
            tarefaPendente = null;
            gerentePendente = null;
            System.out.printf("[AGENTE %d] REJEICAO recebida para tarefa %d.%n", porta, tarefaId);
        }
    }

    private static BigInteger fatorial(int n) {
        if (n < 0) {
            throw new IllegalArgumentException("fatorial requer parametro nao negativo");
        }
        BigInteger resultado = BigInteger.ONE;
        for (int i = 2; i <= n; i++) {
            resultado = resultado.multiply(BigInteger.valueOf(i));
        }
        return resultado;
    }

    private static InetSocketAddress origem(DatagramPacket pacote) {
        return new InetSocketAddress(pacote.getAddress(), pacote.getPort());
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
}
