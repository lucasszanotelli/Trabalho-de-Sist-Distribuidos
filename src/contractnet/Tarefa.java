package contractnet;

/** Dados imutaveis de uma tarefa anunciada pelo gerente. */
public final class Tarefa {
    private final int id;
    private final String tipo;
    private final int parametro;

    public Tarefa(int id, String tipo, int parametro) {
        this.id = id;
        this.tipo = tipo;
        this.parametro = parametro;
    }

    public int getId() {
        return id;
    }

    public String getTipo() {
        return tipo;
    }

    public int getParametro() {
        return parametro;
    }

    public int getFatorDeCusto() {
        return parametro;
    }

    @Override
    public String toString() {
        return "Tarefa{id=" + id + ", tipo=" + tipo + ", parametro=" + parametro + '}';
    }
}
