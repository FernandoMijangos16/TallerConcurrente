package taller.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class MostradorRefaccionesTest {

    @Test
    void productorConsumidorRespetaCapacidadYSinPerdidaNiDuplicados() throws Exception {
        int capacidad = 2;
        int numMecanicos = 5;
        int pedidosPorMecanico = 6;
        int totalEsperado = numMecanicos * pedidosPorMecanico;

        MostradorRefacciones mostrador = new MostradorRefacciones(capacidad);
        Set<Integer> pedidosRecibidos = ConcurrentHashMap.newKeySet();
        AtomicInteger maxColaObservada = new AtomicInteger(0);
        AtomicInteger maxEntregasObservadas = new AtomicInteger(0);

        // 2 consumidores/productores de entregas (Almacenistas)
        List<Thread> almacenistas = new ArrayList<>();
        for (int a = 1; a <= 2; a++) {
            final int idAlm = a;
            almacenistas.add(Thread.ofVirtual().start(() -> {
                try {
                    while (true) {
                        PedidoRefaccion pedido = mostrador.tomarSiguientePedido();
                        if (pedido == null) {
                            break;
                        }
                        MostradorRefacciones.EstadoMostrador st = mostrador.obtenerEstadoInmutable();
                        maxColaObservada.accumulateAndGet(st.pedidosPendientes().size(), Math::max);
                        Thread.sleep(4L);
                        mostrador.colocarRefaccionLista(pedido, idAlm, 20L);
                        MostradorRefacciones.EstadoMostrador st2 = mostrador.obtenerEstadoInmutable();
                        maxEntregasObservadas.accumulateAndGet(st2.entregasListas().size(), Math::max);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        // 5 productores de pedidos / consumidores de su entrega (Mecánicos)
        List<Thread> mecanicos = new ArrayList<>();
        for (int m = 1; m <= numMecanicos; m++) {
            final int idMec = m;
            mecanicos.add(Thread.ofVirtual().start(() -> {
                try {
                    for (int k = 0; k < pedidosPorMecanico; k++) {
                        PedidoRefaccion p = mostrador.depositarPedido(
                                idMec * 100 + k, idMec, TipoRefaccion.BALATAS_FRENO, 10L);
                        MostradorRefacciones.EstadoMostrador st = mostrador.obtenerEstadoInmutable();
                        maxColaObservada.accumulateAndGet(st.pedidosPendientes().size(), Math::max);

                        RefaccionLista r = mostrador.recogerRefaccion(p.idPedido());
                        assertEquals(p.idPedido(), r.idPedido());
                        assertTrue(pedidosRecibidos.add(r.idPedido()),
                                "Cada refacción debe entregarse exactamente una vez");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        for (Thread m : mecanicos) {
            m.join(10_000L);
        }
        mostrador.cerrar();
        for (Thread a : almacenistas) {
            a.join(5_000L);
        }

        assertEquals(totalEsperado, pedidosRecibidos.size());
        assertTrue(maxColaObservada.get() <= capacidad);
        assertTrue(maxEntregasObservadas.get() <= capacidad);

        MostradorRefacciones.EstadoMostrador finalSt = mostrador.obtenerEstadoInmutable();
        assertEquals(totalEsperado, finalSt.totalPedidosGenerados());
        assertEquals(totalEsperado, finalSt.totalRefaccionesEntregadas());
        assertEquals(0, finalSt.mecanicosEsperandoEspacio());
        assertEquals(0, finalSt.almacenistasEsperandoPedido());
        assertEquals(0, finalSt.mecanicosEsperandoEntrega());
        assertTrue(finalSt.pedidosPendientes().isEmpty());
        assertTrue(finalSt.entregasListas().isEmpty());
    }

    @Test
    void cerrarDespiertaConsumidorEnEsperaDevolviendoNull() throws Exception {
        MostradorRefacciones mostrador = new MostradorRefacciones(2);
        Thread consumidor = Thread.ofVirtual().start(() -> {
            try {
                assertNull(mostrador.tomarSiguientePedido());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread.sleep(25L);
        mostrador.cerrar();
        consumidor.join(2_000L);
        assertTrue(!consumidor.isAlive());
    }
}
