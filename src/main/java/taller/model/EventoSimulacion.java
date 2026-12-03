package taller.model;

public record EventoSimulacion(
        long tiempoTranscurridoMs,
        TipoEvento tipo,
        String actor,
        String mensaje
) {
    public String formatearLinea() {
        long seg = tiempoTranscurridoMs / 1000;
        long dec = (tiempoTranscurridoMs % 1000) / 100;
        return String.format("[%02d.%ds] [%s] %s: %s", seg, dec, tipo.name(), actor, mensaje);
    }
}
