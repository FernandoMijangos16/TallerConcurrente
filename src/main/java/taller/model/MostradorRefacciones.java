package taller.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Monitor explícito implementado con ReentrantLock justo y variables Condition.
 * Resuelve el problema clásico Productor-Consumidor de capacidad acotada en dos direcciones:
 * 1) Cola de pedidos: Mecánicos (productores) -> Almacenistas (consumidores).
 * 2) Bandeja de entregas: Almacenistas (productores) -> Mecánicos (consumidores de su pedido).
 */
public class MostradorRefacciones {

    private final int capacidad;
    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition pedidosNoLleno = lock.newCondition();
    private final Condition pedidosNoVacio = lock.newCondition();
    private final Condition entregasNoLleno = lock.newCondition();
    private final Condition entregaDisponible = lock.newCondition();

    private final Deque<PedidoRefaccion> colaPedidos = new ArrayDeque<>();
    private final Map<Integer, RefaccionLista> bandejaEntregas = new LinkedHashMap<>();

    private boolean activo = true;
    private int secuenciaPedidos = 0;
    private int totalPedidosGenerados = 0;
    private int totalRefaccionesEntregadas = 0;

    // Contadores encapsulados de hilos esperando en cada Condition para visibilidad en tiempo real
    private int mecanicosEsperandoEspacio = 0;
    private int almacenistasEsperandoPedido = 0;
    private int almacenistasEsperandoBandeja = 0;
    private int mecanicosEsperandoEntrega = 0;

    public MostradorRefacciones(int capacidad) {
        if (capacidad < 1) {
            throw new IllegalArgumentException("La capacidad del mostrador debe ser al menos 1.");
        }
        this.capacidad = capacidad;
    }

    /**
     * El mecánico deposita un pedido de refacción. Si la cola alcanzó su capacidad máxima,
     * espera dentro de un ciclo while en la condición pedidosNoLleno.
     */
    public PedidoRefaccion depositarPedido(int idVehiculo, int idMecanico, TipoRefaccion tipo, long ahoraMs)
            throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (colaPedidos.size() >= capacidad && activo) {
                mecanicosEsperandoEspacio++;
                try {
                    pedidosNoLleno.await();
                } finally {
                    mecanicosEsperandoEspacio--;
                }
            }
            if (!activo) {
                throw new InterruptedException("Mostrador cerrado al depositar pedido.");
            }
            int idPedido = ++secuenciaPedidos;
            PedidoRefaccion pedido = new PedidoRefaccion(idPedido, idVehiculo, idMecanico, tipo, ahoraMs);
            colaPedidos.addLast(pedido);
            totalPedidosGenerados++;
            pedidosNoVacio.signalAll();
            return pedido;
        } finally {
            lock.unlock();
        }
    }

    /**
     * El almacenista toma el siguiente pedido pendiente. Si no hay pedidos, espera en un ciclo while
     * sobre pedidosNoVacio. Devuelve null únicamente cuando el taller cierra y ya no quedan pedidos.
     */
    public PedidoRefaccion tomarSiguientePedido() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (colaPedidos.isEmpty() && activo) {
                almacenistasEsperandoPedido++;
                try {
                    pedidosNoVacio.await();
                } finally {
                    almacenistasEsperandoPedido--;
                }
            }
            if (colaPedidos.isEmpty()) {
                return null;
            }
            PedidoRefaccion pedido = colaPedidos.removeFirst();
            pedidosNoLleno.signalAll();
            return pedido;
        } finally {
            lock.unlock();
        }
    }

    /**
     * El almacenista coloca la refacción preparada en la bandeja de entregas acotada.
     * Si la bandeja está llena, espera en un ciclo while sobre entregasNoLleno.
     */
    public RefaccionLista colocarRefaccionLista(PedidoRefaccion pedido, int idAlmacenista, long ahoraMs)
            throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (bandejaEntregas.size() >= capacidad && activo) {
                almacenistasEsperandoBandeja++;
                try {
                    entregasNoLleno.await();
                } finally {
                    almacenistasEsperandoBandeja--;
                }
            }
            if (!activo) {
                throw new InterruptedException("Mostrador cerrado al colocar entrega.");
            }
            RefaccionLista lista = new RefaccionLista(
                    pedido.idPedido(),
                    pedido.idVehiculo(),
                    pedido.idMecanico(),
                    idAlmacenista,
                    pedido.tipo(),
                    ahoraMs
            );
            bandejaEntregas.put(pedido.idPedido(), lista);
            totalRefaccionesEntregadas++;
            entregaDisponible.signalAll();
            return lista;
        } finally {
            lock.unlock();
        }
    }

    /**
     * El mecánico espera a que su pedido específico aparezca en la bandeja de entregas.
     * Usa ciclo while sobre entregaDisponible y libera espacio señalizando entregasNoLleno.
     */
    public RefaccionLista recogerRefaccion(int idPedido) throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (!bandejaEntregas.containsKey(idPedido) && activo) {
                mecanicosEsperandoEntrega++;
                try {
                    entregaDisponible.await();
                } finally {
                    mecanicosEsperandoEntrega--;
                }
            }
            RefaccionLista entrega = bandejaEntregas.remove(idPedido);
            if (entrega == null) {
                throw new InterruptedException("Mostrador cerrado antes de recibir la refacción #" + idPedido);
            }
            entregasNoLleno.signalAll();
            return entrega;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Cierra el monitor y despierta a todos los hilos bloqueados para una terminación limpia.
     */
    public void cerrar() {
        lock.lock();
        try {
            activo = false;
            pedidosNoLleno.signalAll();
            pedidosNoVacio.signalAll();
            entregasNoLleno.signalAll();
            entregaDisponible.signalAll();
        } finally {
            lock.unlock();
        }
    }

    public record EstadoMostrador(
            int capacidad,
            List<PedidoRefaccion> pedidosPendientes,
            List<RefaccionLista> entregasListas,
            int totalPedidosGenerados,
            int totalRefaccionesEntregadas,
            int mecanicosEsperandoEspacio,
            int almacenistasEsperandoPedido,
            int almacenistasEsperandoBandeja,
            int mecanicosEsperandoEntrega
    ) {}

    public EstadoMostrador obtenerEstadoInmutable() {
        lock.lock();
        try {
            return new EstadoMostrador(
                    capacidad,
                    List.copyOf(colaPedidos),
                    List.copyOf(bandejaEntregas.values()),
                    totalPedidosGenerados,
                    totalRefaccionesEntregadas,
                    mecanicosEsperandoEspacio,
                    almacenistasEsperandoPedido,
                    almacenistasEsperandoBandeja,
                    mecanicosEsperandoEntrega
            );
        } finally {
            lock.unlock();
        }
    }

    public int getCapacidad() {
        return capacidad;
    }
}
