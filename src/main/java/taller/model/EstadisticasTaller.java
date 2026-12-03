package taller.model;

/**
 * Resumen inmutable de métricas de desempeño concurrente del taller.
 */
public record EstadisticasTaller(
        int totalVehiculosConfigurados,
        int vehiculosLlegados,
        int vehiculosAtendidos,
        int pedidosGenerados,
        int refaccionesEntregadas,
        double esperaPromedioBahiaMs,
        long esperaMaximaBahiaMs,
        double esperaPromedioRefaccionMs,
        double tiempoPromedioEstanciaMs,
        double porcentajeOcupacionBahias,
        double porcentajeOcupacionMecanicos,
        double porcentajeOcupacionAlmacenistas,
        long duracionTotalMs
) {
    public static EstadisticasTaller vacias(int totalConfigurados) {
        return new EstadisticasTaller(totalConfigurados, 0, 0, 0, 0, 0.0, 0L, 0.0, 0.0, 0.0, 0.0, 0.0, 0L);
    }
}
