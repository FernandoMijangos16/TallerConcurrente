package taller.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ZonaBahiasTest {

    @Test
    void semaforoNuncaExcedeCapacidadMaximaBajoAltaContencion() throws Exception {
        int capacidad = 3;
        int totalHilos = 24;
        ZonaBahias bahias = new ZonaBahias(capacidad);

        AtomicInteger dentroSimultaneos = new AtomicInteger(0);
        AtomicInteger picoMaximoObservado = new AtomicInteger(0);
        CountDownLatch salida = new CountDownLatch(1);
        List<Thread> hilos = new ArrayList<>();

        for (int i = 1; i <= totalHilos; i++) {
            final int idVehiculo = i;
            Thread t = Thread.ofVirtual().start(() -> {
                try {
                    salida.await();
                    int slot = bahias.adquirirBahia(idVehiculo, 10L);
                    try {
                        int actual = dentroSimultaneos.incrementAndGet();
                        picoMaximoObservado.accumulateAndGet(actual, Math::max);
                        Thread.sleep(15L);
                    } finally {
                        dentroSimultaneos.decrementAndGet();
                        bahias.liberarBahia(slot, idVehiculo, 30L);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            hilos.add(t);
        }

        salida.countDown();
        for (Thread t : hilos) {
            t.join(5_000L);
        }

        assertTrue(picoMaximoObservado.get() <= capacidad,
                "Nunca deben existir más vehículos dentro que la capacidad del Semaphore");
        assertEquals(capacidad, picoMaximoObservado.get(),
                "Bajo contención deben aprovecharse todas las bahías");
        assertEquals(capacidad, bahias.getPermisosDisponibles(),
                "Todos los permisos deben haberse devuelto al finalizar");
        assertEquals(0, bahias.getOcupadasActuales());
        assertEquals(0, bahias.getVehiculosEsperando());
    }

    @Test
    void interrupcionEnColaNoCorrompePermisosNiContadorEspera() throws Exception {
        ZonaBahias bahias = new ZonaBahias(1);
        int slotOcupado = bahias.adquirirBahia(1, 0L);

        CountDownLatch bloqueadoListo = new CountDownLatch(1);
        Thread bloqueado = Thread.ofVirtual().start(() -> {
            bloqueadoListo.countDown();
            assertThrows(InterruptedException.class, () -> bahias.adquirirBahia(2, 10L));
        });

        assertTrue(bloqueadoListo.await(2, TimeUnit.SECONDS));
        Thread.sleep(25L);
        bloqueado.interrupt();
        bloqueado.join(2_000L);

        assertEquals(0, bahias.getVehiculosEsperando());
        bahias.liberarBahia(slotOcupado, 1, 50L);
        assertEquals(1, bahias.getPermisosDisponibles());
        assertTrue(bahias.calcularPorcentajeOcupacion(50L) > 0.0);
    }
}
