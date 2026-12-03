package taller.model;

/**
 * Interfaz Observer propia para desacoplar completamente el modelo de la capa ViewModel/View.
 */
public interface SimulacionListener {

    void onSnapshotActualizado(SnapshotTaller snapshot);

    void onEventoRegistrado(EventoSimulacion evento);

    void onSimulacionFinalizada(EstadisticasTaller estadisticas, boolean detenidaPorUsuario);
}
