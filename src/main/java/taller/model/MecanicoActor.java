package taller.model;

/**
 * Actor concurrente: Mecánico automotriz.
 * Se ejecuta en su propio hilo virtual. Duerme en DespachoTaller cuando no hay vehículos (Barbero Dormilón),
 * produce pedidos en MostradorRefacciones y consume la refacción preparada para terminar la reparación.
 */
public class MecanicoActor implements Runnable {

    private final int idMecanico;
    private final long tiempoServicioBaseMs;
    private final TallerSimulador simulador;
    private final ZonaBahias zonaBahias;
    private final DespachoTaller despacho;
    private final MostradorRefacciones mostrador;
    private final RelojSimulacion reloj;

    public MecanicoActor(
            int idMecanico,
            long tiempoServicioBaseMs,
            TallerSimulador simulador,
            ZonaBahias zonaBahias,
            DespachoTaller despacho,
            MostradorRefacciones mostrador,
            RelojSimulacion reloj
    ) {
        this.idMecanico = idMecanico;
        this.tiempoServicioBaseMs = tiempoServicioBaseMs;
        this.simulador = simulador;
        this.zonaBahias = zonaBahias;
        this.despacho = despacho;
        this.mostrador = mostrador;
        this.reloj = reloj;
    }

    @Override
    public void run() {
        try {
            while (reloj.isActivo()) {
                simulador.actualizarEstadoMecanico(idMecanico, EstadoMecanico.DESCANSANDO, -1, -1, null);

                OrdenServicio orden = despacho.tomarSiguienteOrden(idMecanico);
                if (orden == null) {
                    break;
                }

                long inicioTrabajoMs = reloj.tiempoEfectivoMs();
                int idVehiculo = orden.getIdVehiculo();
                int indiceBahia = orden.getIndiceBahia();
                TipoRefaccion pieza = orden.getFallaDetectada();

                try {
                    reloj.esperarPuntoSeguro();
                    zonaBahias.asignarMecanicoABahia(indiceBahia, idMecanico);

                    // Fase 1: Diagnóstico en bahía
                    simulador.actualizarEstadoMecanico(
                            idMecanico, EstadoMecanico.DIAGNOSTICANDO, idVehiculo, indiceBahia, pieza);
                    simulador.actualizarEstadoVehiculo(
                            idVehiculo, EstadoVehiculo.EN_DIAGNOSTICO, indiceBahia, idMecanico, pieza);
                    simulador.publicarEvento(
                            TipoEvento.BARBERO_DESPACHO,
                            "Mecánico #" + idMecanico,
                            "Atiende Vehículo #" + idVehiculo + " en Bahía #" + (indiceBahia + 1)
                    );

                    long msDiagnostico = Math.max(40L, Math.round(tiempoServicioBaseMs * 0.42));
                    reloj.dormirEscalable(msDiagnostico);

                    // Fase 2: Solicitud de refacción en el monitor Productor-Consumidor
                    simulador.actualizarEstadoMecanico(
                            idMecanico, EstadoMecanico.SOLICITANDO_REFACCION, idVehiculo, indiceBahia, pieza);
                    simulador.actualizarEstadoVehiculo(
                            idVehiculo, EstadoVehiculo.ESPERANDO_REFACCION, indiceBahia, idMecanico, pieza);

                    long inicioEsperaPiezaMs = reloj.tiempoEfectivoMs();
                    PedidoRefaccion pedido = mostrador.depositarPedido(
                            idVehiculo, idMecanico, pieza, inicioEsperaPiezaMs);
                    simulador.publicarEvento(
                            TipoEvento.MONITOR_MOSTRADOR,
                            "Mecánico #" + idMecanico,
                            "Depositó pedido #" + pedido.idPedido() + " (" + pieza.getNombre() + ")"
                    );

                    // Fase 3: Espera de refacción lista en el monitor
                    simulador.actualizarEstadoMecanico(
                            idMecanico, EstadoMecanico.ESPERANDO_REFACCION, idVehiculo, indiceBahia, pieza);
                    mostrador.recogerRefaccion(pedido.idPedido());
                    long esperaRefaccionMs = Math.max(0L, reloj.tiempoEfectivoMs() - inicioEsperaPiezaMs);
                    simulador.registrarEsperaRefaccion(esperaRefaccionMs);

                    reloj.esperarPuntoSeguro();

                    // Fase 4: Instalación y reparación final en bahía
                    simulador.actualizarEstadoMecanico(
                            idMecanico, EstadoMecanico.REPARANDO, idVehiculo, indiceBahia, pieza);
                    simulador.actualizarEstadoVehiculo(
                            idVehiculo, EstadoVehiculo.EN_REPARACION, indiceBahia, idMecanico, pieza);

                    long msReparacion = Math.max(40L, Math.round(tiempoServicioBaseMs * 0.58));
                    reloj.dormirEscalable(msReparacion);

                    despacho.finalizarOrden(orden);
                    simulador.publicarEvento(
                            TipoEvento.SERVICIO_COMPLETADO,
                            "Mecánico #" + idMecanico,
                            "Completó reparación de Vehículo #" + idVehiculo
                    );
                } finally {
                    long trabajadoMs = Math.max(0L, reloj.tiempoEfectivoMs() - inicioTrabajoMs);
                    simulador.registrarTrabajoMecanico(trabajadoMs);
                    zonaBahias.asignarMecanicoABahia(indiceBahia, null);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            simulador.actualizarEstadoMecanico(idMecanico, EstadoMecanico.FINALIZADO, -1, -1, null);
        }
    }
}
