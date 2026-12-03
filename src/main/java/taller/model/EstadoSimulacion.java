package taller.model;

public enum EstadoSimulacion {
    CONFIGURACION("Configuración"),
    EN_EJECUCION("En ejecución"),
    PAUSADA("Pausada"),
    DETENIDA("Detenida"),
    FINALIZADA("Finalizada");

    private final String etiqueta;

    EstadoSimulacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
