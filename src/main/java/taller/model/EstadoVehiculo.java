package taller.model;

public enum EstadoVehiculo {
    LLEGANDO("Llegando"),
    ESPERANDO_BAHIA("En fila de bahía"),
    ESPERANDO_MECANICO("En bahía (esp. mecánico)"),
    EN_DIAGNOSTICO("En diagnóstico"),
    ESPERANDO_REFACCION("Esperando refacción"),
    EN_REPARACION("En reparación"),
    ATENDIDO("Atendido"),
    CANCELADO("Cancelado");

    private final String etiqueta;

    EstadoVehiculo(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
