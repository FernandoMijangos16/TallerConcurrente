package taller.model;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Motor principal de la simulación concurrente del Taller Mecánico Automotriz.
 * Pertenece exclusivamente a la capa Model: no importa JavaFX ni FXGL y publica
 * todos sus cambios mediante la interfaz Observer SimulacionListener.
 */
public class TallerSimulador {

    private final List<SimulacionListener> listeners = new CopyOnWriteArrayList<>();

    private volatile ParametrosSimulacion parametros = ParametrosSimulacion.porDefecto();
    private volatile EstadoSimulacion estadoSimulacion = EstadoSimulacion.CONFIGURACION;
    private volatile double velocidadConfigurada = 1.0;

    private volatile RelojSimulacion reloj;
    private volatile ZonaBahias zonaBahias;
    private volatile MostradorRefacciones mostrador;
    private volatile DespachoTaller despacho;

    private final Map<Integer, SnapshotTaller.VistaVehiculo> vistaVehiculos = new ConcurrentHashMap<>();
    private final Map<Integer, SnapshotTaller.VistaMecanico> vistaMecanicos = new ConcurrentHashMap<>();
    private final Map<Integer, SnapshotTaller.VistaAlmacenista> vistaAlmacenistas = new ConcurrentHashMap<>();

    private final Map<Integer, Long> inicioTareaMecanico = new ConcurrentHashMap<>();
    private final Map<Integer, Long> inicioTareaAlmacenista = new ConcurrentHashMap<>();

    private final List<Thread> hilosActores = new CopyOnWriteArrayList<>();
    private volatile Thread hiloCoordinador;
    private volatile Thread hiloTelemetria;
    private volatile CountDownLatch latchFinSimulacion = new CountDownLatch(0);

    private final AtomicInteger vehiculosLlegados = new AtomicInteger(0);
    private final AtomicInteger conteoIngresosBahia = new AtomicInteger(0);
    private final AtomicInteger vehiculosAtendidos = new AtomicInteger(0);
    private final AtomicLong esperaBahiaAcumuladaMs = new AtomicLong(0L);
    private final AtomicLong esperaBahiaMaximaMs = new AtomicLong(0L);
    private final AtomicLong esperaRefaccionAcumuladaMs = new AtomicLong(0L);
    private final AtomicInteger conteoEsperasRefaccion = new AtomicInteger(0);
    private final AtomicLong estanciaTotalAcumuladaMs = new AtomicLong(0L);
    private final AtomicLong trabajoMecanicosAcumuladoMs = new AtomicLong(0L);
    private final AtomicLong trabajoAlmacenistasAcumuladoMs = new AtomicLong(0L);

    private final AtomicBoolean cierreNotificado = new AtomicBoolean(false);
    private final AtomicBoolean detenidaPorUsuario = new AtomicBoolean(false);

    public void agregarListener(SimulacionListener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    public void eliminarListener(SimulacionListener listener) {
        listeners.remove(listener);
    }

    public synchronized void configurar(ParametrosSimulacion nuevosParametros) {
        if (estadoSimulacion == EstadoSimulacion.EN_EJECUCION || estadoSimulacion == EstadoSimulacion.PAUSADA) {
            throw new IllegalStateException("No se pueden modificar los parámetros mientras la simulación está activa.");
        }
        List<String> errores = nuevosParametros.validar();
        if (!errores.isEmpty()) {
            throw new IllegalArgumentException(String.join(" ", errores));
        }
        this.parametros = nuevosParametros;
        this.estadoSimulacion = EstadoSimulacion.CONFIGURACION;
        this.zonaBahias = null;
        this.mostrador = null;
        this.despacho = null;
        this.reloj = null;
        limpiarMetricas();
        limpiarEstadoVisual();
        emitirSnapshot();
    }

    public ParametrosSimulacion getParametros() {
        return parametros;
    }

    public EstadoSimulacion getEstadoSimulacion() {
        return estadoSimulacion;
    }

    /**
     * Crea los recursos compartidos y arranca un hilo virtual independiente por cada actor.
     */
    public synchronized void iniciar() {
        if (estadoSimulacion == EstadoSimulacion.EN_EJECUCION || estadoSimulacion == EstadoSimulacion.PAUSADA) {
            return;
        }
        ParametrosSimulacion cfg = this.parametros;
        limpiarMetricas();
        limpiarEstadoVisual();

        this.reloj = new RelojSimulacion();
        this.reloj.setFactorVelocidad(velocidadConfigurada);
        this.zonaBahias = new ZonaBahias(cfg.capacidadBahias());
        this.mostrador = new MostradorRefacciones(cfg.capacidadMostrador());
        this.despacho = new DespachoTaller();

        this.cierreNotificado.set(false);
        this.detenidaPorUsuario.set(false);
        this.hilosActores.clear();
        this.latchFinSimulacion = new CountDownLatch(1);
        this.estadoSimulacion = EstadoSimulacion.EN_EJECUCION;

        List<Thread> hilosTrabajadores = new ArrayList<>();

        // 1. Arrancar hilos virtuales de Mecánicos
        for (int m = 1; m <= cfg.numMecanicos(); m++) {
            vistaMecanicos.put(m, new SnapshotTaller.VistaMecanico(m, EstadoMecanico.DESCANSANDO, -1, -1, -1, null));
            MecanicoActor actor = new MecanicoActor(
                    m,
                    cfg.tiempoServicioMecanicoMs(),
                    this,
                    zonaBahias,
                    despacho,
                    mostrador,
                    reloj
            );
            Thread t = Thread.ofVirtual().name("mecanico-" + m).start(actor);
            hilosActores.add(t);
            hilosTrabajadores.add(t);
        }

        // 2. Arrancar hilos virtuales de Almacenistas
        for (int a = 1; a <= cfg.numAlmacenistas(); a++) {
            vistaAlmacenistas.put(a, new SnapshotTaller.VistaAlmacenista(
                    a, EstadoAlmacenista.ESPERANDO_PEDIDO, -1, -1, null));
            AlmacenistaActor actor = new AlmacenistaActor(
                    a,
                    cfg.tiempoPreparacionAlmacenMs(),
                    this,
                    mostrador,
                    reloj
            );
            Thread t = Thread.ofVirtual().name("almacenista-" + a).start(actor);
            hilosActores.add(t);
            hilosTrabajadores.add(t);
        }

        publicarEvento(
                TipoEvento.SISTEMA,
                "Taller",
                String.format("Simulación iniciada (%d vehículos, %d bahías, %d mecánicos, %d almacenistas)",
                        cfg.totalVehiculos(), cfg.capacidadBahias(), cfg.numMecanicos(), cfg.numAlmacenistas())
        );
        emitirSnapshot();

        // 3. Hilo de telemetría periódica (refresca reloj y % de uso cada 200 ms en vivo)
        RelojSimulacion relojActual = this.reloj;
        this.hiloTelemetria = Thread.ofVirtual().name("telemetria-taller").start(() -> {
            try {
                while (relojActual.isActivo() && !Thread.currentThread().isInterrupted()) {
                    Thread.sleep(200L);
                    if (relojActual.isActivo() && !relojActual.isPausado()) {
                        emitirSnapshot();
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        // 4. Hilo coordinador de llegadas y cierre ordenado de jornada
        this.hiloCoordinador = Thread.ofVirtual().name("coordinador-taller").start(() ->
                ejecutarCicloJornada(cfg, hilosTrabajadores)
        );
    }

    private void ejecutarCicloJornada(ParametrosSimulacion cfg, List<Thread> hilosTrabajadores) {
        List<Thread> hilosVehiculos = new ArrayList<>(cfg.totalVehiculos());
        try {
            for (int v = 1; v <= cfg.totalVehiculos(); v++) {
                if (!reloj.isActivo()) {
                    break;
                }
                if (v > 1) {
                    double factorVariacion = 0.8 + ((v % 5) * 0.1);
                    long esperaLlegada = Math.max(20L, Math.round(cfg.tiempoLlegadaMs() * factorVariacion));
                    reloj.dormirEscalable(esperaLlegada);
                }
                reloj.esperarPuntoSeguro();

                vehiculosLlegados.incrementAndGet();
                TipoRefaccion falla = TipoRefaccion.porIndice(v - 1);
                VehiculoActor vehiculo = new VehiculoActor(v, falla, this, zonaBahias, despacho, reloj);
                Thread tv = Thread.ofVirtual().name("vehiculo-" + v).start(vehiculo);
                hilosActores.add(tv);
                hilosVehiculos.add(tv);
            }

            // Esperar a que todos los vehículos generados terminen su ciclo
            for (Thread tv : hilosVehiculos) {
                tv.join();
            }

            if (!detenidaPorUsuario.get()) {
                despacho.solicitarCierreFinDeJornada();
                mostrador.cerrar();

                for (Thread tw : hilosTrabajadores) {
                    tw.join(Duration.ofSeconds(3));
                }
                reloj.detener();
                Thread tel = this.hiloTelemetria;
                if (tel != null) {
                    tel.interrupt();
                    tel.join(Duration.ofSeconds(1));
                    this.hiloTelemetria = null;
                }
                this.hiloCoordinador = null;
                finalizarSimulacionInterna(false);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            this.hiloCoordinador = null;
            latchFinSimulacion.countDown();
        }
    }

    public synchronized void pausar() {
        if (estadoSimulacion == EstadoSimulacion.EN_EJECUCION && reloj != null) {
            reloj.pausar();
            estadoSimulacion = EstadoSimulacion.PAUSADA;
            publicarEvento(TipoEvento.SISTEMA, "Control", "Simulación en pausa (punto seguro alcanzado).");
            emitirSnapshot();
        }
    }

    public synchronized void reanudar() {
        if (estadoSimulacion == EstadoSimulacion.PAUSADA && reloj != null) {
            reloj.reanudar();
            estadoSimulacion = EstadoSimulacion.EN_EJECUCION;
            publicarEvento(TipoEvento.SISTEMA, "Control", "Simulación reanudada.");
            emitirSnapshot();
        }
    }

    public synchronized void alternarPausa() {
        if (estadoSimulacion == EstadoSimulacion.EN_EJECUCION) {
            pausar();
        } else if (estadoSimulacion == EstadoSimulacion.PAUSADA) {
            reanudar();
        }
    }

    public synchronized void cambiarVelocidad(double nuevoFactor) {
        if (nuevoFactor < 0.25 || nuevoFactor > 10.0) {
            throw new IllegalArgumentException("Factor de velocidad fuera de rango: " + nuevoFactor);
        }
        this.velocidadConfigurada = nuevoFactor;
        if (reloj != null) {
            reloj.setFactorVelocidad(nuevoFactor);
            publicarEvento(TipoEvento.SISTEMA, "Control", String.format("Velocidad ajustada a %.1fx", nuevoFactor));
        }
        emitirSnapshot();
    }

    public double getVelocidadConfigurada() {
        return velocidadConfigurada;
    }

    /**
     * Detiene de forma ordenada todos los hilos activos sin dejar hilos huérfanos.
     */
    public void detener() {
        RelojSimulacion relojLocal;
        DespachoTaller despachoLocal;
        MostradorRefacciones mostradorLocal;
        synchronized (this) {
            if (estadoSimulacion != EstadoSimulacion.EN_EJECUCION && estadoSimulacion != EstadoSimulacion.PAUSADA) {
                return;
            }
            detenidaPorUsuario.set(true);
            relojLocal = this.reloj;
            despachoLocal = this.despacho;
            mostradorLocal = this.mostrador;
        }

        if (relojLocal != null) {
            relojLocal.detener();
        }
        if (despachoLocal != null) {
            despachoLocal.cancelarTodo();
        }
        if (mostradorLocal != null) {
            mostradorLocal.cerrar();
        }

        Thread coord = this.hiloCoordinador;
        if (coord != null) {
            coord.interrupt();
        }
        Thread tel = this.hiloTelemetria;
        if (tel != null) {
            tel.interrupt();
        }
        for (Thread hilo : hilosActores) {
            hilo.interrupt();
        }

        for (Thread hilo : hilosActores) {
            try {
                hilo.join(Duration.ofSeconds(2));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (tel != null) {
            try {
                tel.join(Duration.ofSeconds(1));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (coord != null) {
            try {
                coord.join(Duration.ofSeconds(2));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        this.hiloTelemetria = null;
        this.hiloCoordinador = null;

        finalizarSimulacionInterna(true);
    }

    private void finalizarSimulacionInterna(boolean fueDetenida) {
        if (!cierreNotificado.compareAndSet(false, true)) {
            return;
        }
        estadoSimulacion = fueDetenida ? EstadoSimulacion.DETENIDA : EstadoSimulacion.FINALIZADA;
        EstadisticasTaller statsFinales = construirEstadisticas();
        publicarEvento(
                TipoEvento.SISTEMA,
                "Taller",
                fueDetenida
                        ? "Simulación detenida ordenadamente por el usuario (0 hilos vivos)."
                        : "Jornada concluida: todos los vehículos fueron atendidos (0 hilos vivos)."
        );
        emitirSnapshot();
        for (SimulacionListener listener : listeners) {
            listener.onSimulacionFinalizada(statsFinales, fueDetenida);
        }
    }

    public boolean esperarTerminacion(long timeoutMs) throws InterruptedException {
        return latchFinSimulacion.await(timeoutMs, TimeUnit.MILLISECONDS);
    }

    public int contarHilosActoresVivos() {
        int vivos = 0;
        for (Thread t : hilosActores) {
            if (t.isAlive()) {
                vivos++;
            }
        }
        Thread coord = this.hiloCoordinador;
        if (coord != null && coord.isAlive()) {
            vivos++;
        }
        Thread tel = this.hiloTelemetria;
        if (tel != null && tel.isAlive()) {
            vivos++;
        }
        return vivos;
    }

    // --- Métodos internos invocados por los actores ---

    void actualizarEstadoVehiculo(
            int id,
            EstadoVehiculo estado,
            int bahia,
            int mecanico,
            TipoRefaccion falla
    ) {
        vistaVehiculos.put(id, new SnapshotTaller.VistaVehiculo(id, estado, bahia, mecanico, falla));
        emitirSnapshot();
    }

    void marcarVehiculoAtendido(int id, TipoRefaccion falla, long estanciaMs) {
        estanciaTotalAcumuladaMs.addAndGet(estanciaMs);
        vehiculosAtendidos.incrementAndGet();
        vistaVehiculos.put(id, new SnapshotTaller.VistaVehiculo(id, EstadoVehiculo.ATENDIDO, -1, -1, falla));
        emitirSnapshot();
    }

    void actualizarEstadoMecanico(
            int id,
            EstadoMecanico estado,
            int idVehiculo,
            int bahia,
            int pedidoActual,
            TipoRefaccion pieza
    ) {
        vistaMecanicos.put(id, new SnapshotTaller.VistaMecanico(id, estado, idVehiculo, bahia, pedidoActual, pieza));
        emitirSnapshot();
    }

    void actualizarEstadoAlmacenista(
            int id,
            EstadoAlmacenista estado,
            int idPedido,
            int idMecanicoDestino,
            TipoRefaccion pieza
    ) {
        vistaAlmacenistas.put(id, new SnapshotTaller.VistaAlmacenista(
                id, estado, idPedido, idMecanicoDestino, pieza));
        emitirSnapshot();
    }

    void registrarEsperaBahia(long esperaMs) {
        esperaBahiaAcumuladaMs.addAndGet(esperaMs);
        esperaBahiaMaximaMs.accumulateAndGet(esperaMs, Math::max);
        conteoIngresosBahia.incrementAndGet();
    }

    void registrarEsperaRefaccion(long esperaMs) {
        esperaRefaccionAcumuladaMs.addAndGet(esperaMs);
        conteoEsperasRefaccion.incrementAndGet();
    }

    void iniciarTrabajoMecanico(int idMecanico, long inicioMs) {
        inicioTareaMecanico.put(idMecanico, inicioMs);
    }

    void finalizarTrabajoMecanico(int idMecanico, long finMs) {
        Long inicio = inicioTareaMecanico.remove(idMecanico);
        if (inicio != null) {
            trabajoMecanicosAcumuladoMs.addAndGet(Math.max(0L, finMs - inicio));
        }
    }

    void iniciarTrabajoAlmacenista(int idAlmacenista, long inicioMs) {
        inicioTareaAlmacenista.put(idAlmacenista, inicioMs);
    }

    void finalizarTrabajoAlmacenista(int idAlmacenista, long finMs) {
        Long inicio = inicioTareaAlmacenista.remove(idAlmacenista);
        if (inicio != null) {
            trabajoAlmacenistasAcumuladoMs.addAndGet(Math.max(0L, finMs - inicio));
        }
    }

    void publicarEvento(TipoEvento tipo, String actor, String mensaje) {
        long tMs = (reloj != null) ? reloj.tiempoEfectivoMs() : 0L;
        EventoSimulacion evento = new EventoSimulacion(tMs, tipo, actor, mensaje);
        for (SimulacionListener listener : listeners) {
            listener.onEventoRegistrado(evento);
        }
    }

    public SnapshotTaller obtenerSnapshotActual() {
        ParametrosSimulacion cfg = this.parametros;
        ZonaBahias zb = this.zonaBahias;
        MostradorRefacciones mr = this.mostrador;
        DespachoTaller dt = this.despacho;

        List<SnapshotTaller.VistaVehiculo> listaVehiculos = vistaVehiculos.values().stream()
                .sorted(Comparator.comparingInt(SnapshotTaller.VistaVehiculo::id))
                .toList();

        List<SnapshotTaller.VistaMecanico> listaMecanicos = vistaMecanicos.values().stream()
                .sorted(Comparator.comparingInt(SnapshotTaller.VistaMecanico::id))
                .toList();

        List<SnapshotTaller.VistaAlmacenista> listaAlmacenistas = vistaAlmacenistas.values().stream()
                .sorted(Comparator.comparingInt(SnapshotTaller.VistaAlmacenista::id))
                .toList();

        List<SnapshotTaller.VistaBahia> listaBahias = new ArrayList<>(cfg.capacidadBahias());
        if (zb != null) {
            for (ZonaBahias.EstadoBahiaSlot slot : zb.obtenerSlotsInmutables()) {
                EstadoVehiculo estVeh = null;
                TipoRefaccion fallaVeh = null;
                if (slot.idVehiculo() != null) {
                    SnapshotTaller.VistaVehiculo vv = vistaVehiculos.get(slot.idVehiculo());
                    if (vv != null) {
                        estVeh = vv.estado();
                        fallaVeh = vv.tipoRefaccion();
                    }
                }
                listaBahias.add(new SnapshotTaller.VistaBahia(
                        slot.indice(),
                        slot.idVehiculo() != null,
                        slot.idVehiculo(),
                        slot.idMecanico(),
                        estVeh,
                        fallaVeh
                ));
            }
        } else {
            for (int i = 0; i < cfg.capacidadBahias(); i++) {
                listaBahias.add(new SnapshotTaller.VistaBahia(i, false, null, null, null, null));
            }
        }

        MostradorRefacciones.EstadoMostrador estMostrador = (mr != null)
                ? mr.obtenerEstadoInmutable()
                : new MostradorRefacciones.EstadoMostrador(
                        cfg.capacidadMostrador(), List.of(), List.of(), 0, 0, 0, 0, 0, 0);

        int hilosVivos = (estadoSimulacion == EstadoSimulacion.DETENIDA
                || estadoSimulacion == EstadoSimulacion.FINALIZADA
                || estadoSimulacion == EstadoSimulacion.CONFIGURACION)
                ? 0
                : contarHilosActoresVivos();

        return new SnapshotTaller(
                estadoSimulacion,
                velocidadConfigurada,
                hilosVivos,
                cfg.capacidadBahias(),
                zb != null ? zb.getPermisosDisponibles() : cfg.capacidadBahias(),
                zb != null ? zb.getVehiculosEsperando() : 0,
                dt != null ? dt.getOrdenesEnEspera() : 0,
                cfg.capacidadMostrador(),
                estMostrador.mecanicosEsperandoEspacio(),
                estMostrador.almacenistasEsperandoPedido(),
                estMostrador.almacenistasEsperandoBandeja(),
                estMostrador.mecanicosEsperandoEntrega(),
                List.copyOf(listaBahias),
                listaVehiculos,
                listaMecanicos,
                listaAlmacenistas,
                estMostrador.pedidosPendientes(),
                estMostrador.entregasListas(),
                construirEstadisticas()
        );
    }

    public EstadisticasTaller construirEstadisticas() {
        ParametrosSimulacion cfg = this.parametros;
        long ahoraMs = (reloj != null) ? reloj.tiempoEfectivoMs() : 0L;
        long duracionMs = (reloj != null) ? Math.max(1L, ahoraMs) : 0L;
        int llegados = vehiculosLlegados.get();
        int ingresosBahia = conteoIngresosBahia.get();
        int atendidos = vehiculosAtendidos.get();
        int esperasPieza = conteoEsperasRefaccion.get();

        MostradorRefacciones mr = this.mostrador;
        MostradorRefacciones.EstadoMostrador estMostrador = (mr != null)
                ? mr.obtenerEstadoInmutable()
                : new MostradorRefacciones.EstadoMostrador(
                        cfg.capacidadMostrador(), List.of(), List.of(), 0, 0, 0, 0, 0, 0);

        double promBahia = ingresosBahia > 0
                ? (double) esperaBahiaAcumuladaMs.get() / ingresosBahia
                : 0.0;
        double promRefaccion = esperasPieza > 0
                ? (double) esperaRefaccionAcumuladaMs.get() / esperasPieza
                : 0.0;
        double promEstancia = atendidos > 0
                ? (double) estanciaTotalAcumuladaMs.get() / atendidos
                : 0.0;

        long enCursoMecMs = 0L;
        for (Long inicio : inicioTareaMecanico.values()) {
            enCursoMecMs += Math.max(0L, ahoraMs - inicio);
        }
        long enCursoAlmMs = 0L;
        for (Long inicio : inicioTareaAlmacenista.values()) {
            enCursoAlmMs += Math.max(0L, ahoraMs - inicio);
        }

        double usoBahias = (zonaBahias != null && duracionMs > 0)
                ? zonaBahias.calcularPorcentajeOcupacion(duracionMs)
                : 0.0;
        double usoMecanicos = (reloj != null && duracionMs > 0)
                ? Math.min(100.0, ((trabajoMecanicosAcumuladoMs.get() + enCursoMecMs) * 100.0)
                        / (duracionMs * cfg.numMecanicos()))
                : 0.0;
        double usoAlmacenistas = (reloj != null && duracionMs > 0)
                ? Math.min(100.0, ((trabajoAlmacenistasAcumuladoMs.get() + enCursoAlmMs) * 100.0)
                        / (duracionMs * cfg.numAlmacenistas()))
                : 0.0;

        return new EstadisticasTaller(
                cfg.totalVehiculos(),
                llegados,
                atendidos,
                estMostrador.totalPedidosGenerados(),
                estMostrador.totalRefaccionesEntregadas(),
                promBahia,
                esperaBahiaMaximaMs.get(),
                promRefaccion,
                promEstancia,
                usoBahias,
                usoMecanicos,
                usoAlmacenistas,
                reloj != null ? ahoraMs : 0L
        );
    }

    private void emitirSnapshot() {
        SnapshotTaller snap = obtenerSnapshotActual();
        for (SimulacionListener listener : listeners) {
            listener.onSnapshotActualizado(snap);
        }
    }

    private void limpiarMetricas() {
        vehiculosLlegados.set(0);
        conteoIngresosBahia.set(0);
        vehiculosAtendidos.set(0);
        esperaBahiaAcumuladaMs.set(0L);
        esperaBahiaMaximaMs.set(0L);
        esperaRefaccionAcumuladaMs.set(0L);
        conteoEsperasRefaccion.set(0);
        estanciaTotalAcumuladaMs.set(0L);
        trabajoMecanicosAcumuladoMs.set(0L);
        trabajoAlmacenistasAcumuladoMs.set(0L);
        inicioTareaMecanico.clear();
        inicioTareaAlmacenista.clear();
    }

    private void limpiarEstadoVisual() {
        vistaVehiculos.clear();
        vistaMecanicos.clear();
        vistaAlmacenistas.clear();
        for (int m = 1; m <= parametros.numMecanicos(); m++) {
            vistaMecanicos.put(m, new SnapshotTaller.VistaMecanico(
                    m, EstadoMecanico.DESCANSANDO, -1, -1, -1, null));
        }
        for (int a = 1; a <= parametros.numAlmacenistas(); a++) {
            vistaAlmacenistas.put(a, new SnapshotTaller.VistaAlmacenista(
                    a, EstadoAlmacenista.ESPERANDO_PEDIDO, -1, -1, null));
        }
    }
}
