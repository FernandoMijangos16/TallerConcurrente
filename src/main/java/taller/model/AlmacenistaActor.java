package taller.model;

/**
 * Actor concurrente: Almacenista de refacciones.
 * Se ejecuta en su propio hilo virtual. Consume pedidos de MostradorRefacciones,
 * acude al estante correspondiente en bodega y coloca la entrega en la bandeja acotada del monitor.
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
                simulador.actualizarEstadoAlmacenista(idAlmacenista, EstadoAlmacenista.ESPERANDO_PEDIDO, -1, -1, null);

                PedidoRefaccion pedido = mostrador.tomarSiguientePedido();
                if (pedido == null) {
                    break;
                }

                long inicioPreparacionMs = reloj.tiempoEfectivoMs();
                simulador.iniciarTrabajoAlmacenista(idAlmacenista, inicioPreparacionMs);
                try {
                    reloj.esperarPuntoSeguro();
                    simulador.actualizarEstadoAlmacenista(
                            idAlmacenista,
                            EstadoAlmacenista.BUSCANDO_REFACCION,
                            pedido.idPedido(),
                            pedido.idMecanico(),
                            pedido.tipo()
                    );
                    simulador.publicarEvento(
                            TipoEvento.MONITOR_MOSTRADOR,
                            "Almacenista #" + idAlmacenista,
                            "Acude al estante de " + pedido.tipo().getNombreCorto()
                                    + " para pedido #" + pedido.idPedido()
                    );

                    long msBusqueda = Math.max(25L, Math.round(tiempoPreparacionBaseMs * 0.78));
                    reloj.dormirEscalable(msBusqueda);

                    reloj.esperarPuntoSeguro();
                    simulador.actualizarEstadoAlmacenista(
                            idAlmacenista,
                            EstadoAlmacenista.ENTREGANDO_REFACCION,
                            pedido.idPedido(),
                            pedido.idMecanico(),
                            pedido.tipo()
                    );
                    long msEntrega = Math.max(20L, Math.min(200L, Math.round(tiempoPreparacionBaseMs * 0.22)));
                    reloj.dormirEscalable(msEntrega);

                    mostrador.colocarRefaccionLista(pedido, idAlmacenista, reloj.tiempoEfectivoMs());
                    simulador.publicarEvento(
                            TipoEvento.MONITOR_MOSTRADOR,
                            "Almacenista #" + idAlmacenista,
                            "Entregó " + pedido.tipo().getNombreCorto() + " (R#" + pedido.idPedido()
                                    + ") -> Mecánico #" + pedido.idMecanico()
                    );
                } finally {
                    simulador.finalizarTrabajoAlmacenista(idAlmacenista, reloj.tiempoEfectivoMs());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            simulador.actualizarEstadoAlmacenista(idAlmacenista, EstadoAlmacenista.FINALIZADO, -1, -1, null);
        }
    }
}
