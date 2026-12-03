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
                simulador.actualizarEstadoMecanico(idMecanico, EstadoMecanico.DESCANSANDO, -1, -1, -1, null);

                OrdenServicio orden = despacho.tomarSiguienteOrden(idMecanico);
                if (orden == null) {
                    break;
                }

                long inicioTrabajoMs = reloj.tiempoEfectivoMs();
                simulador.iniciarTrabajoMecanico(idMecanico, inicioTrabajoMs);
                int idVehiculo = orden.getIdVehiculo();
                int indiceBahia = orden.getIndiceBahia();
                TipoRefaccion pieza = orden.getFallaDetectada();

                try {
                    reloj.esperarPuntoSeguro();
                    zonaBahias.asignarMecanicoABahia(indiceBahia, idMecanico);

                    // Fase 1: Diagnóstico en bahía
                    simulador.actualizarEstadoMecanico(
                            idMecanico, EstadoMecanico.DIAGNOSTICANDO, idVehiculo, indiceBahia, -1, pieza);
                    simulador.actualizarEstadoVehiculo(
                            idVehiculo, EstadoVehiculo.EN_DIAGNOSTICO, indiceBahia, idMecanico, pieza);
                    simulador.publicarEvento(
                            TipoEvento.BARBERO_DESPACHO,
                            "Mecánico #" + idMecanico,
                            "Diagnostica Vehículo #" + idVehiculo + " (" + pieza.getNombreCorto()
                                    + ") en Bahía #" + (indiceBahia + 1)
                    );

                    long msDiagnostico = Math.max(40L, Math.round(tiempoServicioBaseMs * 0.38));
                    reloj.dormirEscalable(msDiagnostico);

                    // Fase 2: Traslado a ventanilla del mostrador y depósito de pedido
                    simulador.actualizarEstadoMecanico(
                            idMecanico, EstadoMecanico.SOLICITANDO_REFACCION, idVehiculo, indiceBahia, -1, pieza);
                    simulador.actualizarEstadoVehiculo(
                            idVehiculo, EstadoVehiculo.ESPERANDO_REFACCION, indiceBahia, idMecanico, pieza);

                    long msTrasladoMostrador = Math.max(20L, Math.min(180L, Math.round(tiempoServicioBaseMs * 0.12)));
                    reloj.dormirEscalable(msTrasladoMostrador);

                    long inicioEsperaPiezaMs = reloj.tiempoEfectivoMs();
                    PedidoRefaccion pedido = mostrador.depositarPedido(
                            idVehiculo, idMecanico, pieza, inicioEsperaPiezaMs);
                    simulador.publicarEvento(
                            TipoEvento.MONITOR_MOSTRADOR,
                            "Mecánico #" + idMecanico,
                            "Depositó pedido #" + pedido.idPedido() + " (" + pieza.getNombre() + ")"
                    );

                    // Fase 3: Espera pasiva en el monitor hasta que Almacenista entregue su pedido
                    simulador.actualizarEstadoMecanico(
                            idMecanico,
                            EstadoMecanico.ESPERANDO_REFACCION,
                            idVehiculo,
                            indiceBahia,
                            pedido.idPedido(),
                            pieza
                    );
                    mostrador.recogerRefaccion(pedido.idPedido());
                    long esperaRefaccionMs = Math.max(0L, reloj.tiempoEfectivoMs() - inicioEsperaPiezaMs);
                    simulador.registrarEsperaRefaccion(esperaRefaccionMs);

                    reloj.esperarPuntoSeguro();

                    // Fase 4: Regreso a bahía, instalación de la pieza y cierre de orden
                    simulador.actualizarEstadoMecanico(
                            idMecanico, EstadoMecanico.REPARANDO, idVehiculo, indiceBahia, pedido.idPedido(), pieza);
                    simulador.actualizarEstadoVehiculo(
                            idVehiculo, EstadoVehiculo.EN_REPARACION, indiceBahia, idMecanico, pieza);

                    long msReparacion = Math.max(40L, Math.round(tiempoServicioBaseMs * 0.50));
                    reloj.dormirEscalable(msReparacion);

                    despacho.finalizarOrden(orden);
                    simulador.publicarEvento(
                            TipoEvento.SERVICIO_COMPLETADO,
                            "Mecánico #" + idMecanico,
                            "Instaló " + pieza.getNombreCorto() + " y entregó Vehículo #" + idVehiculo
                    );
                } finally {
                    simulador.finalizarTrabajoMecanico(idMecanico, reloj.tiempoEfectivoMs());
                    zonaBahias.asignarMecanicoABahia(indiceBahia, null);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            simulador.actualizarEstadoMecanico(idMecanico, EstadoMecanico.FINALIZADO, -1, -1, -1, null);
        }
    }
}
