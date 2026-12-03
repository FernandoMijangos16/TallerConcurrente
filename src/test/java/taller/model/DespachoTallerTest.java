package taller.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class DespachoTallerTest {

    @Test
    void barberoDormilonDespiertaMecanicoAlLlegarVehiculo() throws Exception {
        DespachoTaller despacho = new DespachoTaller();
        AtomicReference<OrdenServicio> ordenAtendida = new AtomicReference<>();
        CountDownLatch mecanicoListo = new CountDownLatch(1);
        CountDownLatch servicioConcluido = new CountDownLatch(1);

        Thread mecanico = Thread.ofVirtual().start(() -> {
            try {
                mecanicoListo.countDown();
                OrdenServicio orden = despacho.tomarSiguienteOrden(7);
                assertNotNull(orden);
                ordenAtendida.set(orden);
                Thread.sleep(20L);
                despacho.finalizarOrden(orden);
                servicioConcluido.countDown();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        assertTrue(mecanicoListo.await(2, TimeUnit.SECONDS));
        Thread.sleep(20L);

        OrdenServicio nueva = new OrdenServicio(101, 0, TipoRefaccion.BATERIA_12V);
        despacho.registrarOrden(nueva);
        nueva.esperarConclusion();

        assertTrue(servicioConcluido.await(2, TimeUnit.SECONDS));
        assertTrue(nueva.isCompletada());
        assertEquals(7, nueva.getIdMecanicoAsignado());

        despacho.solicitarCierreFinDeJornada();
        mecanico.join(2_000L);
    }

    @Test
    void cancelarTodoDesbloqueaVehiculosEnEspera() throws Exception {
        DespachoTaller despacho = new DespachoTaller();
        OrdenServicio orden = new OrdenServicio(5, 1, TipoRefaccion.KIT_BUJIAS);
        despacho.registrarOrden(orden);

        Thread vehiculo = Thread.ofVirtual().start(() ->
                assertThrows(InterruptedException.class, orden::esperarConclusion)
        );

        Thread.sleep(25L);
        despacho.cancelarTodo();
        vehiculo.join(2_000L);
        assertEquals(0, despacho.getOrdenesEnEspera());
    }
}
