package taller.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Parámetros configurables del simulador antes de iniciar la ejecución.
 * Inmutable y libre de dependencias gráficas.
 */
public record ParametrosSimulacion(
        int totalVehiculos,
        int numMecanicos,
        int numAlmacenistas,
        int capacidadBahias,
        int capacidadMostrador,
        long tiempoLlegadaMs,
        long tiempoServicioMecanicoMs,
        long tiempoPreparacionAlmacenMs
) {

    public static ParametrosSimulacion porDefecto() {
        return new ParametrosSimulacion(12, 3, 2, 3, 3, 650L, 1200L, 850L);
    }

    public static ParametrosSimulacion cuelloBotellaBahias() {
        return new ParametrosSimulacion(16, 4, 3, 2, 4, 450L, 1400L, 700L);
    }

    public static ParametrosSimulacion cuelloBotellaMostrador() {
        return new ParametrosSimulacion(16, 4, 1, 4, 2, 500L, 950L, 1500L);
    }

    public static ParametrosSimulacion rapidoParaPruebas() {
        return new ParametrosSimulacion(8, 3, 2, 2, 2, 40L, 80L, 60L);
    }

    /**
     * Valida todos los rangos de entrada y devuelve la lista de errores encontrados.
     */
    public List<String> validar() {
        List<String> errores = new ArrayList<>();
        if (totalVehiculos < 1 || totalVehiculos > 100) {
            errores.add("El total de vehículos debe estar entre 1 y 100.");
        }
        if (numMecanicos < 1 || numMecanicos > 12) {
            errores.add("El número de mecánicos debe estar entre 1 y 12.");
        }
        if (numAlmacenistas < 1 || numAlmacenistas > 10) {
            errores.add("El número de almacenistas debe estar entre 1 y 10.");
        }
        if (capacidadBahias < 1 || capacidadBahias > 8) {
            errores.add("La capacidad de bahías (semáforo) debe estar entre 1 y 8.");
        }
        if (capacidadMostrador < 1 || capacidadMostrador > 10) {
            errores.add("La capacidad del mostrador (monitor) debe estar entre 1 y 10.");
        }
        if (tiempoLlegadaMs < 20 || tiempoLlegadaMs > 10_000) {
            errores.add("El tiempo entre llegadas debe estar entre 20 ms y 10000 ms.");
        }
        if (tiempoServicioMecanicoMs < 30 || tiempoServicioMecanicoMs > 15_000) {
            errores.add("El tiempo de servicio mecánico debe estar entre 30 ms y 15000 ms.");
        }
        if (tiempoPreparacionAlmacenMs < 20 || tiempoPreparacionAlmacenMs > 15_000) {
            errores.add("El tiempo de preparación en almacén debe estar entre 20 ms y 15000 ms.");
        }
        return List.copyOf(errores);
    }
}
