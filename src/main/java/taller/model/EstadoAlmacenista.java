package taller.model;

public enum EstadoAlmacenista {
    ESPERANDO_PEDIDO("Esp. pedido"),
    BUSCANDO_REFACCION("Buscando en bodega"),
    ENTREGANDO_REFACCION("Entregando pieza"),
    FINALIZADO("Turno cerrado");

    private final String etiqueta;

    EstadoAlmacenista(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
