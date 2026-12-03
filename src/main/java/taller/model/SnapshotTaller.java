package taller.model;

import java.util.List;

/**
 * Fotografía inmutable del estado completo del taller para la capa ViewModel.
 */
public record SnapshotTaller(
        EstadoSimulacion estadoSimulacion,
        double factorVelocidad,
        int capacidadBahias,
        int permisosDisponiblesBahias,
        int vehiculosEnFilaBahia,
        int ordenesEsperandoMecanico,
        int capacidadMostrador,
        List<VistaBahia> bahias,
        List<VistaVehiculo> vehiculos,
        List<VistaMecanico> mecanicos,
        List<VistaAlmacenista> almacenistas,
        List<PedidoRefaccion> colaPedidosMostrador,
        List<RefaccionLista> bandejaEntregasMostrador,
        EstadisticasTaller estadisticas
) {

    public record VistaBahia(
            int indice,
            boolean ocupada,
            Integer idVehiculo,
            Integer idMecanico,
            EstadoVehiculo estadoVehiculo
    ) {}

    public record VistaVehiculo(
            int id,
            EstadoVehiculo estado,
            int bahiaAsignada,
            int mecanicoAsignado,
            TipoRefaccion tipoRefaccion
    ) {}

    public record VistaMecanico(
            int id,
            EstadoMecanico estado,
            int vehiculoActual,
            int bahiaActual,
            TipoRefaccion refaccionSolicitada
    ) {}

    public record VistaAlmacenista(
            int id,
            EstadoAlmacenista estado,
            int pedidoActual,
            TipoRefaccion refaccionActual
    ) {}
}
