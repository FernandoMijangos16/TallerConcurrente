package taller.model;

public enum EstadoMecanico {
    DESCANSANDO("Descansando"),
    DIAGNOSTICANDO("Diagnosticando"),
    SOLICITANDO_REFACCION("Pidiendo pieza"),
    ESPERANDO_REFACCION("Esp. refacción"),
    REPARANDO("Reparando"),
    FINALIZADO("Turno cerrado");

    private final String etiqueta;

    EstadoMecanico(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
