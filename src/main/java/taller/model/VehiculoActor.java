package taller.model;

/**
 * Actor concurrente: Vehículo cliente.
 * Se ejecuta en su propio hilo virtual y compite por una bahía hidráulica (Semaphore),
 * despierta a un mecánico disponible (Barbero Dormilón) y espera la conclusión de su reparación.
 */
public class VehiculoActor implements Runnable {

    private final int idVehiculo;
    private final TipoRefaccion fallaRequerida;
    private final TallerSimulador simulador;
    private final ZonaBahias zonaBahias;
    private final DespachoTaller despacho;
    private final RelojSimulacion reloj;

    public VehiculoActor(
            int idVehiculo,
            TipoRefaccion fallaRequerida,
            TallerSimulador simulador,
            ZonaBahias zonaBahias,
            DespachoTaller despacho,
            RelojSimulacion reloj
    ) {
        this.idVehiculo = idVehiculo;
        this.fallaRequerida = fallaRequerida;
        this.simulador = simulador;
        this.zonaBahias = zonaBahias;
        this.despacho = despacho;
        this.reloj = reloj;
    }

    @Override
    public void run() {
        long llegadaMs = reloj.tiempoEfectivoMs();
        simulador.actualizarEstadoVehiculo(idVehiculo, EstadoVehiculo.LLEGANDO, -1, -1, fallaRequerida);
        simulador.publicarEvento(
                TipoEvento.LLEGADA_VEHICULO,
                "Vehículo #" + idVehiculo,
                "Ingresa al taller requiriendo " + fallaRequerida.getNombre()
        );

        try {
            reloj.dormirEscalable(140L);
            simulador.actualizarEstadoVehiculo(idVehiculo, EstadoVehiculo.ESPERANDO_BAHIA, -1, -1, fallaRequerida);

            long inicioEsperaBahiaMs = reloj.tiempoEfectivoMs();
            int indiceBahia = zonaBahias.adquirirBahia(idVehiculo, inicioEsperaBahiaMs);
            try {
                reloj.esperarPuntoSeguro();
                long finEsperaBahiaMs = reloj.tiempoEfectivoMs();
                simulador.registrarEsperaBahia(Math.max(0L, finEsperaBahiaMs - inicioEsperaBahiaMs));

                simulador.actualizarEstadoVehiculo(
                        idVehiculo,
                        EstadoVehiculo.ESPERANDO_MECANICO,
                        indiceBahia,
                        -1,
                        fallaRequerida
                );
                simulador.publicarEvento(
                        TipoEvento.SEMAFORO_BAHIA,
                        "Vehículo #" + idVehiculo,
                        String.format("Ocupó Bahía #%d [%s] (permisos libres: %d/%d)",
                                indiceBahia + 1,
                                fallaRequerida.getNombreCorto(),
                                zonaBahias.getPermisosDisponibles(),
                                zonaBahias.getCapacidad())
                );

                OrdenServicio orden = new OrdenServicio(idVehiculo, indiceBahia, fallaRequerida);
                despacho.registrarOrden(orden);

                // Espera pasiva en el monitor OrdenServicio hasta que el mecánico concluya
                orden.esperarConclusion();
                reloj.esperarPuntoSeguro();
                reloj.dormirEscalable(90L);
            } finally {
                // Garantía estricta: el permiso del Semaphore SIEMPRE se libera en finally
                long salidaBahiaMs = reloj.tiempoEfectivoMs();
                zonaBahias.liberarBahia(indiceBahia, idVehiculo, salidaBahiaMs);
                simulador.publicarEvento(
                        TipoEvento.SEMAFORO_BAHIA,
                        "Vehículo #" + idVehiculo,
                        String.format("Liberó Bahía #%d (permisos libres: %d/%d)",
                                indiceBahia + 1,
                                zonaBahias.getPermisosDisponibles(),
                                zonaBahias.getCapacidad())
                );
            }

            long estanciaTotalMs = Math.max(0L, reloj.tiempoEfectivoMs() - llegadaMs);
            simulador.marcarVehiculoAtendido(idVehiculo, fallaRequerida, estanciaTotalMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            simulador.actualizarEstadoVehiculo(idVehiculo, EstadoVehiculo.CANCELADO, -1, -1, fallaRequerida);
        }
    }
}
