package contractnet;

import java.nio.charset.StandardCharsets;

/** Codificacao textual das mensagens do Contract Net Protocol. */
public final class Protocolo {
    public static final int TAMANHO_BUFFER = 8192;

    private Protocolo() {
    }

    public static byte[] codificar(String mensagem) {
        return mensagem.getBytes(StandardCharsets.UTF_8);
    }

    public static String decodificar(byte[] dados, int comprimento) {
        return new String(dados, 0, comprimento, StandardCharsets.UTF_8).trim();
    }

    public static String cfp(Tarefa tarefa) {
        return String.format("CFP;%d;%s;%d", tarefa.getId(), tarefa.getTipo(), tarefa.getParametro());
    }

    public static String proposta(int tarefaId, int porta, long custo, int carga) {
        return String.format("PROPOSTA;%d;%d;%d;%d", tarefaId, porta, custo, carga);
    }

    public static String adjudicacao(Tarefa tarefa) {
        return String.format("ADJUDICACAO;%d;%s;%d", tarefa.getId(), tarefa.getTipo(), tarefa.getParametro());
    }

    public static String rejeicao(int tarefaId) {
        return String.format("REJEICAO;%d", tarefaId);
    }

    public static String resultado(int tarefaId, int porta, String valor, long duracaoMs) {
        return String.format("RESULTADO;%d;%d;%s;%d", tarefaId, porta, valor, duracaoMs);
    }

    public static String[] campos(String mensagem) {
        return mensagem.split(";", -1);
    }
}
