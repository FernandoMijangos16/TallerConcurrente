package taller.model;

/**
 * Actor concurrente: Almacenista de refacciones.
 * Se ejecuta en su propio hilo virtual. Consume pedidos de MostradorRefacciones,
 * busca y prepara la pieza en bodega, y coloca la entrega en la bandeja acotada del monitor.
 */
public class AlmacenistaActor implements Runnable {

    private final int idAlmacenista;
    private final long tiempoPreparacionBaseMs;
    private final TallerSimulador simulador;
    private final MostradorRefacciones mostrador;
    private final RelojSimulacion reloj;

    public AlmacenistaActor(
            int idAlmacenista,
            long tiempoPreparacionBaseMs,
            TallerSimulador simulador,
            MostradorRefacciones mostrador,
            RelojSimulacion reloj
    ) {
        this.idAlmacenista = idAlmacenista;
        this.tiempoPreparacionBaseMs = tiempoPreparacionBaseMs;
        this.simulador = simulador;
        this.mostrador = mostrador;
        this.reloj = reloj;
    }

    @Override
    public void run() {
        try {
            while (reloj.isActivo()) {
                simulador.actualizarEstadoAlmacenista(idAlmacenista, EstadoAlmacenista.ESPERANDO_PEDIDO, -1, null);

                PedidoRefaccion pedido = mostrador.tomarSiguientePedido();
                if (pedido == null) {
                    break;
                }

                long inicioPreparacionMs = reloj.tiempoEfectivoMs();
                try {
                    reloj.esperarPuntoSeguro();
                    simulador.actualizarEstadoAlmacenista(
                            idAlmacenista,
                            EstadoAlmacenista.BUSCANDO_REFACCION,
                            pedido.idPedido(),
                            pedido.tipo()
                    );
                    simulador.publicarEvento(
                            TipoEvento.MONITOR_MOSTRADOR,
                            "Almacenista #" + idAlmacenista,
                            "Surtirá pedido #" + pedido.idPedido() + " (" + pedido.tipo().getNombre() + ")"
                    );

                    reloj.dormirEscalable(tiempoPreparacionBaseMs);

                    simulador.actualizarEstadoAlmacenista(
                            idAlmacenista,
                            EstadoAlmacenista.ENTREGANDO_REFACCION,
                            pedido.idPedido(),
                            pedido.tipo()
                    );
                    mostrador.colocarRefaccionLista(pedido, idAlmacenista, reloj.tiempoEfectivoMs());
                    reloj.dormirEscalable(60L);

                    simulador.publicarEvento(
                            TipoEvento.MONITOR_MOSTRADOR,
                            "Almacenista #" + idAlmacenista,
                            "Entregó pieza de pedido #" + pedido.idPedido() + " para Mecánico #" + pedido.idMecanico()
                    );
                } finally {
                    long ocupadoMs = Math.max(0L, reloj.tiempoEfectivoMs() - inicioPreparacionMs);
                    simulador.registrarTrabajoAlmacenista(ocupadoMs);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            simulador.actualizarEstadoAlmacenista(idAlmacenista, EstadoAlmacenista.FINALIZADO, -1, null);
        }
    }
}
