package taller.model;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Recurso compartido de capacidad limitada gobernado por un Semáforo contador justo (FIFO).
 * Representa las N bahías hidráulicas idénticas del taller mecánico.
 */
public class ZonaBahias {

    private final int capacidad;
    private final Semaphore semaforoBahias;
    private final ReentrantLock lockEstado = new ReentrantLock();

    private final Integer[] vehiculoEnBahia;
    private final Integer[] mecanicoEnBahia;
    private final AtomicInteger vehiculosEsperando = new AtomicInteger(0);

    private int ocupadasActuales = 0;
    private long ultimoCambioMs = 0L;
    private long bahiaTiempoAcumuladoMs = 0L;

    public ZonaBahias(int capacidad) {
        if (capacidad < 1) {
            throw new IllegalArgumentException("La capacidad de bahías debe ser al menos 1.");
        }
        this.capacidad = capacidad;
        // Semáforo justo (fair = true) para garantizar orden FIFO y evitar inanición
        this.semaforoBahias = new Semaphore(capacidad, true);
        this.vehiculoEnBahia = new Integer[capacidad];
        this.mecanicoEnBahia = new Integer[capacidad];
    }

    /**
     * Adquiere un permiso del semáforo y asigna una bahía física libre al vehículo.
     * Si ocurre un fallo inesperado al asignar el cajón, libera el permiso en un bloque catch.
     */
    public int adquirirBahia(int idVehiculo, long ahoraMs) throws InterruptedException {
        vehiculosEsperando.incrementAndGet();
        try {
            semaforoBahias.acquire();
        } finally {
            vehiculosEsperando.decrementAndGet();
        }

        boolean asignada = false;
        lockEstado.lock();
        try {
            integrarOcupacion(ahoraMs);
            for (int i = 0; i < capacidad; i++) {
                if (vehiculoEnBahia[i] == null) {
                    vehiculoEnBahia[i] = idVehiculo;
                    mecanicoEnBahia[i] = null;
                    ocupadasActuales++;
                    asignada = true;
                    return i;
                }
            }
            throw new IllegalStateException("Inconsistencia: permiso adquirido pero sin bahía física libre.");
        } finally {
            lockEstado.unlock();
            if (!asignada) {
                semaforoBahias.release();
            }
        }
    }

    /**
     * Libera la bahía física y devuelve el permiso al semáforo garantizando release() en finally.
     */
    public void liberarBahia(int indiceBahia, int idVehiculo, long ahoraMs) {
        try {
            lockEstado.lock();
            try {
                if (indiceBahia >= 0 && indiceBahia < capacidad
                        && vehiculoEnBahia[indiceBahia] != null
                        && vehiculoEnBahia[indiceBahia] == idVehiculo) {
                    integrarOcupacion(ahoraMs);
                    vehiculoEnBahia[indiceBahia] = null;
                    mecanicoEnBahia[indiceBahia] = null;
                    ocupadasActuales = Math.max(0, ocupadasActuales - 1);
                }
            } finally {
                lockEstado.unlock();
            }
        } finally {
            semaforoBahias.release();
        }
    }

    public void asignarMecanicoABahia(int indiceBahia, Integer idMecanico) {
        lockEstado.lock();
        try {
            if (indiceBahia >= 0 && indiceBahia < capacidad && vehiculoEnBahia[indiceBahia] != null) {
                mecanicoEnBahia[indiceBahia] = idMecanico;
            }
        } finally {
            lockEstado.unlock();
        }
    }

    private void integrarOcupacion(long ahoraMs) {
        long delta = Math.max(0L, ahoraMs - ultimoCambioMs);
        bahiaTiempoAcumuladoMs += delta * ocupadasActuales;
        ultimoCambioMs = Math.max(ultimoCambioMs, ahoraMs);
    }

    public double calcularPorcentajeOcupacion(long ahoraMs) {
        lockEstado.lock();
        try {
            long delta = Math.max(0L, ahoraMs - ultimoCambioMs);
            long totalOcupadoMs = bahiaTiempoAcumuladoMs + (delta * ocupadasActuales);
            long capacidadTotalMs = Math.max(1L, ahoraMs) * capacidad;
            return Math.min(100.0, (totalOcupadoMs * 100.0) / capacidadTotalMs);
        } finally {
            lockEstado.unlock();
        }
    }

    public int getCapacidad() {
        return capacidad;
    }

    public int getPermisosDisponibles() {
        return semaforoBahias.availablePermits();
    }

    public int getVehiculosEsperando() {
        return vehiculosEsperando.get();
    }

    public int getOcupadasActuales() {
        lockEstado.lock();
        try {
            return ocupadasActuales;
        } finally {
            lockEstado.unlock();
        }
    }

    public record EstadoBahiaSlot(int indice, Integer idVehiculo, Integer idMecanico) {}

    public List<EstadoBahiaSlot> obtenerSlotsInmutables() {
        lockEstado.lock();
        try {
            List<EstadoBahiaSlot> copia = new ArrayList<>(capacidad);
            for (int i = 0; i < capacidad; i++) {
                copia.add(new EstadoBahiaSlot(i, vehiculoEnBahia[i], mecanicoEnBahia[i]));
            }
            return List.copyOf(copia);
        } finally {
            lockEstado.unlock();
        }
    }
}
