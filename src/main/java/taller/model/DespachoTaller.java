package taller.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Monitor intrínseco (synchronized + wait/notifyAll) que resuelve el problema clásico
 * del Barbero Dormilón entre los Mecánicos y los Vehículos que ingresan a bahía.
 * Mientras no hay vehículos esperando diagnóstico, los mecánicos duermen sin espera activa.
 */
public class DespachoTaller {

    private final Deque<OrdenServicio> colaAtencion = new ArrayDeque<>();
    private final List<OrdenServicio> ordenesActivas = new ArrayList<>();
    private boolean cierreSolicitado = false;

    /**
     * Un vehículo recién estacionado registra su orden y despierta a los mecánicos en descanso.
     */
    public synchronized void registrarOrden(OrdenServicio orden) throws InterruptedException {
        if (cierreSolicitado) {
            orden.cancelar();
            throw new InterruptedException("El despacho del taller ya está cerrado.");
        }
        colaAtencion.addLast(orden);
        ordenesActivas.add(orden);
        notifyAll();
    }

    /**
     * El mecánico toma la siguiente orden FIFO o duerme en un ciclo while si no hay vehículos.
     * Devuelve null cuando el taller cierra su jornada y la cola quedó vacía.
     */
    public synchronized OrdenServicio tomarSiguienteOrden(int idMecanico) throws InterruptedException {
        while (colaAtencion.isEmpty() && !cierreSolicitado) {
            wait();
        }
        if (colaAtencion.isEmpty()) {
            return null;
        }
        OrdenServicio orden = colaAtencion.removeFirst();
        orden.asignarMecanico(idMecanico);
        return orden;
    }

    public synchronized void finalizarOrden(OrdenServicio orden) {
        orden.marcarCompletada();
        ordenesActivas.remove(orden);
    }

    /**
     * Indica que ya no llegarán más vehículos; cuando se vacíe la cola, los mecánicos terminarán.
     */
    public synchronized void solicitarCierreFinDeJornada() {
        cierreSolicitado = true;
        notifyAll();
    }

    /**
     * Cancela de inmediato todas las órdenes activas y despierta tanto a mecánicos como a vehículos.
     */
    public synchronized void cancelarTodo() {
        cierreSolicitado = true;
        colaAtencion.clear();
        for (OrdenServicio orden : ordenesActivas) {
            orden.cancelar();
        }
        ordenesActivas.clear();
        notifyAll();
    }

    public synchronized int getOrdenesEnEspera() {
        return colaAtencion.size();
    }
}
