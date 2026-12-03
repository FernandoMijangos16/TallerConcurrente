package taller.viewmodel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import taller.model.EstadisticasTaller;
import taller.model.EstadoSimulacion;
import taller.model.EventoSimulacion;
import taller.model.ParametrosSimulacion;
import taller.model.SimulacionListener;
import taller.model.SnapshotTaller;
import taller.model.TallerSimulador;

/**
 * Capa ViewModel (MVVM).
 * Se suscribe al modelo mediante SimulacionListener, traduce eventos concurrentes a propiedades
 * observables de JavaFX en el hilo de UI (vía Executor inyectable) y expone comandos a la vista.
 * No importa FXGL ni javafx.scene.
 */
public class SimuladorViewModel implements SimulacionListener {

    private static final int MAX_EVENTOS_BITACORA = 80;

    private final TallerSimulador modelo;
    private final Executor uiExecutor;

    // Coalescencia de snapshots para no saturar la cola de eventos de JavaFX
    private final AtomicReference<SnapshotTaller> snapshotPendiente = new AtomicReference<>();
    private final AtomicBoolean actualizacionSnapshotEnCurso = new AtomicBoolean(false);

    // Propiedades de parámetros editables (configuración previa)
    private final StringProperty entradaVehiculos = new SimpleStringProperty();
    private final StringProperty entradaMecanicos = new SimpleStringProperty();
    private final StringProperty entradaAlmacenistas = new SimpleStringProperty();
    private final StringProperty entradaBahias = new SimpleStringProperty();
    private final StringProperty entradaMostrador = new SimpleStringProperty();
    private final StringProperty entradaTiempoLlegada = new SimpleStringProperty();
    private final StringProperty entradaTiempoMecanico = new SimpleStringProperty();
    private final StringProperty entradaTiempoAlmacen = new SimpleStringProperty();
    private final StringProperty mensajeErrorConfig = new SimpleStringProperty("");

    // Estado observable de control
    private final ObjectProperty<EstadoSimulacion> estadoSimulacion =
            new SimpleObjectProperty<>(EstadoSimulacion.CONFIGURACION);
    private final StringProperty textoEstado = new SimpleStringProperty("Configuración");
    private final IntegerProperty hilosActivos = new SimpleIntegerProperty(0);
    private final BooleanProperty puedeIniciar = new SimpleBooleanProperty(true);
    private final BooleanProperty puedePausar = new SimpleBooleanProperty(false);
    private final BooleanProperty enPausa = new SimpleBooleanProperty(false);
    private final BooleanProperty puedeDetener = new SimpleBooleanProperty(false);
    private final BooleanProperty tieneResumenDisponible = new SimpleBooleanProperty(false);
    private final BooleanProperty mostrarPanelConfiguracion = new SimpleBooleanProperty(true);
    private final BooleanProperty mostrarResumenFinal = new SimpleBooleanProperty(false);
    private final DoubleProperty factorVelocidad = new SimpleDoubleProperty(1.0);

    // Estado observable de recursos y métricas
    private final ObjectProperty<SnapshotTaller> snapshotActual = new SimpleObjectProperty<>();
    private final ObjectProperty<EstadisticasTaller> estadisticasFinales = new SimpleObjectProperty<>();
    private final IntegerProperty permisosBahiaLibres = new SimpleIntegerProperty(0);
    private final IntegerProperty capacidadBahias = new SimpleIntegerProperty(0);
    private final IntegerProperty vehiculosEnFilaBahia = new SimpleIntegerProperty(0);
    private final IntegerProperty ordenesDespacho = new SimpleIntegerProperty(0);
    private final IntegerProperty vehiculosAtendidos = new SimpleIntegerProperty(0);
    private final IntegerProperty totalVehiculos = new SimpleIntegerProperty(0);
    private final DoubleProperty progresoOcupacionBahias = new SimpleDoubleProperty(0.0);
    private final DoubleProperty progresoOcupacionMecanicos = new SimpleDoubleProperty(0.0);
    private final DoubleProperty progresoOcupacionAlmacenistas = new SimpleDoubleProperty(0.0);
    private final StringProperty resumenMetricasVivo = new SimpleStringProperty("");
    private final StringProperty resumenFinalTexto = new SimpleStringProperty("");

    private final ObservableList<String> estadoActoresVivo = FXCollections.observableArrayList();
    private final ObservableList<String> bitacoraEventos = FXCollections.observableArrayList();

    public SimuladorViewModel(TallerSimulador modelo) {
        this(modelo, tarea -> {
            if (Platform.isFxApplicationThread()) {
                tarea.run();
            } else {
                Platform.runLater(tarea);
            }
        });
    }

    public SimuladorViewModel(TallerSimulador modelo, Executor uiExecutor) {
        this.modelo = Objects.requireNonNull(modelo, "El modelo no puede ser nulo");
        this.uiExecutor = Objects.requireNonNull(uiExecutor, "El executor de UI no puede ser nulo");
        cargarCamposDesdeParametros(modelo.getParametros());
        aplicarSnapshotEnHiloUi(modelo.obtenerSnapshotActual());
        this.modelo.agregarListener(this);
    }

    // --- Comandos expuestos a la Vista ---

    public void cargarPresetBalanceado() {
        cargarPreset(ParametrosSimulacion.porDefecto());
    }

    public void cargarPresetCuelloBahias() {
        cargarPreset(ParametrosSimulacion.cuelloBotellaBahias());
    }

    public void cargarPresetCuelloMostrador() {
        cargarPreset(ParametrosSimulacion.cuelloBotellaMostrador());
    }

    private void cargarPreset(ParametrosSimulacion preset) {
        cargarCamposDesdeParametros(preset);
        aplicarConfiguracion();
    }

    public boolean aplicarConfiguracion() {
        try {
            int vehiculos = parsearEntero(entradaVehiculos.get(), "Total de vehículos");
            int mecanicos = parsearEntero(entradaMecanicos.get(), "Número de mecánicos");
            int almacenistas = parsearEntero(entradaAlmacenistas.get(), "Número de almacenistas");
            int bahias = parsearEntero(entradaBahias.get(), "Capacidad de bahías");
            int mostrador = parsearEntero(entradaMostrador.get(), "Capacidad del mostrador");
            long tLlegada = parsearLong(entradaTiempoLlegada.get(), "Tiempo entre llegadas");
            long tMecanico = parsearLong(entradaTiempoMecanico.get(), "Tiempo de servicio mecánico");
            long tAlmacen = parsearLong(entradaTiempoAlmacen.get(), "Tiempo de almacén");

            ParametrosSimulacion nuevos = new ParametrosSimulacion(
                    vehiculos, mecanicos, almacenistas, bahias, mostrador, tLlegada, tMecanico, tAlmacen
            );
            List<String> errores = nuevos.validar();
            if (!errores.isEmpty()) {
                mensajeErrorConfig.set(errores.getFirst());
                return false;
            }
            modelo.configurar(nuevos);
            mensajeErrorConfig.set("");
            return true;
        } catch (IllegalArgumentException | IllegalStateException ex) {
            mensajeErrorConfig.set(ex.getMessage());
            return false;
        }
    }

    public boolean iniciarSimulacion() {
        EstadoSimulacion actual = estadoSimulacion.get();
        if (actual == EstadoSimulacion.EN_EJECUCION || actual == EstadoSimulacion.PAUSADA) {
            return false;
        }
        if (!aplicarConfiguracion()) {
            mostrarPanelConfiguracion.set(true);
            return false;
        }
        bitacoraEventos.clear();
        mostrarPanelConfiguracion.set(false);
        mostrarResumenFinal.set(false);
        tieneResumenDisponible.set(false);
        modelo.iniciar();
        return true;
    }

    public void alternarPausa() {
        modelo.alternarPausa();
    }

    public void cambiarVelocidad(double nuevoFactor) {
        modelo.cambiarVelocidad(nuevoFactor);
    }

    public void detenerSimulacion() {
        modelo.detener();
    }

    public void abrirPanelConfiguracion() {
        EstadoSimulacion actual = estadoSimulacion.get();
        if (actual != EstadoSimulacion.EN_EJECUCION && actual != EstadoSimulacion.PAUSADA) {
            mostrarResumenFinal.set(false);
            mostrarPanelConfiguracion.set(true);
        }
    }

    public void cerrarPanelConfiguracion() {
        if (aplicarConfiguracion()) {
            mostrarPanelConfiguracion.set(false);
        }
    }

    public void mostrarResumenEstadistico() {
        if (tieneResumenDisponible.get()) {
            mostrarPanelConfiguracion.set(false);
            mostrarResumenFinal.set(true);
        }
    }

    public void cerrarResumenFinal() {
        mostrarResumenFinal.set(false);
    }

    // --- Implementación del patrón Observer (SimulacionListener) ---

    @Override
    public void onSnapshotActualizado(SnapshotTaller snapshot) {
        snapshotPendiente.set(snapshot);
        if (actualizacionSnapshotEnCurso.compareAndSet(false, true)) {
            uiExecutor.execute(this::drenarSnapshotsPendientes);
        }
    }

    private void drenarSnapshotsPendientes() {
        try {
            SnapshotTaller ultimo;
            while ((ultimo = snapshotPendiente.getAndSet(null)) != null) {
                aplicarSnapshotEnHiloUi(ultimo);
            }
        } finally {
            actualizacionSnapshotEnCurso.set(false);
            if (snapshotPendiente.get() != null && actualizacionSnapshotEnCurso.compareAndSet(false, true)) {
                uiExecutor.execute(this::drenarSnapshotsPendientes);
            }
        }
    }

    @Override
    public void onEventoRegistrado(EventoSimulacion evento) {
        String linea = evento.formatearLinea();
        uiExecutor.execute(() -> {
            bitacoraEventos.addFirst(linea);
            if (bitacoraEventos.size() > MAX_EVENTOS_BITACORA) {
                bitacoraEventos.remove(MAX_EVENTOS_BITACORA, bitacoraEventos.size());
            }
        });
    }

    @Override
    public void onSimulacionFinalizada(EstadisticasTaller stats, boolean detenidaPorUsuario) {
        uiExecutor.execute(() -> {
            estadisticasFinales.set(stats);
            resumenFinalTexto.set(formatearResumenFinal(stats, detenidaPorUsuario));
            tieneResumenDisponible.set(true);
            mostrarResumenFinal.set(true);
        });
    }

    private void aplicarSnapshotEnHiloUi(SnapshotTaller snap) {
        snapshotActual.set(snap);
        EstadoSimulacion est = snap.estadoSimulacion();
        estadoSimulacion.set(est);
        textoEstado.set(est.getEtiqueta());
        hilosActivos.set(snap.hilosVirtualesActivos());

        boolean corriendoOPausada = (est == EstadoSimulacion.EN_EJECUCION || est == EstadoSimulacion.PAUSADA);
        puedeIniciar.set(!corriendoOPausada);
        puedePausar.set(corriendoOPausada);
        enPausa.set(est == EstadoSimulacion.PAUSADA);
        puedeDetener.set(corriendoOPausada);

        factorVelocidad.set(snap.factorVelocidad());
        permisosBahiaLibres.set(snap.permisosDisponiblesBahias());
        capacidadBahias.set(snap.capacidadBahias());
        vehiculosEnFilaBahia.set(snap.vehiculosEnFilaBahia());
        ordenesDespacho.set(snap.ordenesEsperandoMecanico());

        EstadisticasTaller st = snap.estadisticas();
        vehiculosAtendidos.set(st.vehiculosAtendidos());
        totalVehiculos.set(st.totalVehiculosConfigurados());
        progresoOcupacionBahias.set(Math.max(0.0, Math.min(1.0, st.porcentajeOcupacionBahias() / 100.0)));
        progresoOcupacionMecanicos.set(Math.max(0.0, Math.min(1.0, st.porcentajeOcupacionMecanicos() / 100.0)));
        progresoOcupacionAlmacenistas.set(Math.max(0.0, Math.min(1.0, st.porcentajeOcupacionAlmacenistas() / 100.0)));
        resumenMetricasVivo.set(formatearMetricasEnVivo(snap, st));
        estadoActoresVivo.setAll(construirResumenActoresVivo(snap));
    }

    private List<String> construirResumenActoresVivo(SnapshotTaller snap) {
        List<String> filas = new ArrayList<>();
        for (SnapshotTaller.VistaMecanico m : snap.mecanicos()) {
            String pieza = m.refaccionSolicitada() != null ? m.refaccionSolicitada().getNombreCorto() : "";
            String tarea = switch (m.estado()) {
                case DESCANSANDO -> "En guardia (esperando vehículo)";
                case DIAGNOSTICANDO -> "Diagnosticando V#" + m.vehiculoActual()
                        + " [" + pieza + "] en Bahía #" + (m.bahiaActual() + 1);
                case SOLICITANDO_REFACCION -> "En ventanilla pidiendo " + pieza + " (V#" + m.vehiculoActual() + ")";
                case ESPERANDO_REFACCION -> "Esperando entrega P#" + m.pedidoActual() + " [" + pieza + "]";
                case REPARANDO -> "Instalando " + pieza + " a V#" + m.vehiculoActual()
                        + " en Bahía #" + (m.bahiaActual() + 1);
                case FINALIZADO -> "Turno cerrado";
            };
            filas.add(String.format("M#%d · %s", m.id(), tarea));
        }
        for (SnapshotTaller.VistaAlmacenista a : snap.almacenistas()) {
            String pieza = a.refaccionActual() != null ? a.refaccionActual().getNombreCorto() : "";
            String tarea = switch (a.estado()) {
                case ESPERANDO_PEDIDO -> "Listo junto al mostrador (esperando pedido)";
                case BUSCANDO_REFACCION -> "Estante [" + pieza + "] surtiendo P#" + a.pedidoActual();
                case ENTREGANDO_REFACCION -> "Dejando R#" + a.pedidoActual()
                        + " [" + pieza + "] -> M#" + a.mecanicoDestino();
                case FINALIZADO -> "Turno cerrado";
            };
            filas.add(String.format("A#%d · %s", a.id(), tarea));
        }
        return filas;
    }

    private String formatearMetricasEnVivo(SnapshotTaller snap, EstadisticasTaller st) {
        return String.format(
                "Atendidos: %d / %d  (Llegados: %d) | Tiempo: %.1f s\n"
                        + "Espera prom. bahía: %.0f ms (máx: %d ms)\n"
                        + "Espera prom. refacción: %.0f ms | Estancia: %.0f ms\n"
                        + "Pedidos producidos/entregados: %d / %d",
                st.vehiculosAtendidos(),
                st.totalVehiculosConfigurados(),
                st.vehiculosLlegados(),
                st.duracionTotalMs() / 1000.0,
                st.esperaPromedioBahiaMs(),
                st.esperaMaximaBahiaMs(),
                st.esperaPromedioRefaccionMs(),
                st.tiempoPromedioEstanciaMs(),
                st.pedidosGenerados(),
                st.refaccionesEntregadas()
        );
    }

    private String formatearResumenFinal(EstadisticasTaller st, boolean detenida) {
        String encabezado = detenida
                ? "SIMULACIÓN DETENIDA ORDENADAMENTE (0 hilos activos restantes)"
                : "JORNADA COMPLETADA CON ÉXITO (0 hilos activos restantes)";
        return String.format(
                "%s\n\n"
                        + "• Vehículos atendidos: %d de %d (llegaron %d)\n"
                        + "• Pedidos de refacción producidos/entregados: %d / %d\n"
                        + "• Tiempo promedio de espera por bahía: %.1f ms (máximo: %d ms)\n"
                        + "• Tiempo promedio de espera por refacción: %.1f ms\n"
                        + "• Tiempo promedio total en taller: %.1f ms\n"
                        + "• Ocupación de bahías (Semaphore): %.1f%%\n"
                        + "• Ocupación de mecánicos: %.1f%%\n"
                        + "• Ocupación de almacenistas: %.1f%%\n"
                        + "• Duración efectiva simulada: %.2f s",
                encabezado,
                st.vehiculosAtendidos(),
                st.totalVehiculosConfigurados(),
                st.vehiculosLlegados(),
                st.pedidosGenerados(),
                st.refaccionesEntregadas(),
                st.esperaPromedioBahiaMs(),
                st.esperaMaximaBahiaMs(),
                st.esperaPromedioRefaccionMs(),
                st.tiempoPromedioEstanciaMs(),
                st.porcentajeOcupacionBahias(),
                st.porcentajeOcupacionMecanicos(),
                st.porcentajeOcupacionAlmacenistas(),
                st.duracionTotalMs() / 1000.0
        );
    }

    private void cargarCamposDesdeParametros(ParametrosSimulacion p) {
        entradaVehiculos.set(String.valueOf(p.totalVehiculos()));
        entradaMecanicos.set(String.valueOf(p.numMecanicos()));
        entradaAlmacenistas.set(String.valueOf(p.numAlmacenistas()));
        entradaBahias.set(String.valueOf(p.capacidadBahias()));
        entradaMostrador.set(String.valueOf(p.capacidadMostrador()));
        entradaTiempoLlegada.set(String.valueOf(p.tiempoLlegadaMs()));
        entradaTiempoMecanico.set(String.valueOf(p.tiempoServicioMecanicoMs()));
        entradaTiempoAlmacen.set(String.valueOf(p.tiempoPreparacionAlmacenMs()));
    }

    private int parsearEntero(String valor, String nombreCampo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("El campo '" + nombreCampo + "' es obligatorio.");
        }
        try {
            return Integer.parseInt(valor.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("'" + nombreCampo + "' debe ser un número entero válido.");
        }
    }

    private long parsearLong(String valor, String nombreCampo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("El campo '" + nombreCampo + "' es obligatorio.");
        }
        try {
            return Long.parseLong(valor.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("'" + nombreCampo + "' debe ser un número entero en milisegundos.");
        }
    }

    // --- Getters de propiedades observables ---

    public StringProperty entradaVehiculosProperty() { return entradaVehiculos; }
    public StringProperty entradaMecanicosProperty() { return entradaMecanicos; }
    public StringProperty entradaAlmacenistasProperty() { return entradaAlmacenistas; }
    public StringProperty entradaBahiasProperty() { return entradaBahias; }
    public StringProperty entradaMostradorProperty() { return entradaMostrador; }
    public StringProperty entradaTiempoLlegadaProperty() { return entradaTiempoLlegada; }
    public StringProperty entradaTiempoMecanicoProperty() { return entradaTiempoMecanico; }
    public StringProperty entradaTiempoAlmacenProperty() { return entradaTiempoAlmacen; }
    public ReadOnlyStringProperty mensajeErrorConfigProperty() { return mensajeErrorConfig; }

    public ReadOnlyObjectProperty<EstadoSimulacion> estadoSimulacionProperty() { return estadoSimulacion; }
    public ReadOnlyStringProperty textoEstadoProperty() { return textoEstado; }
    public ReadOnlyIntegerProperty hilosActivosProperty() { return hilosActivos; }
    public ReadOnlyBooleanProperty puedeIniciarProperty() { return puedeIniciar; }
    public ReadOnlyBooleanProperty puedePausarProperty() { return puedePausar; }
    public ReadOnlyBooleanProperty enPausaProperty() { return enPausa; }
    public ReadOnlyBooleanProperty puedeDetenerProperty() { return puedeDetener; }
    public ReadOnlyBooleanProperty tieneResumenDisponibleProperty() { return tieneResumenDisponible; }
    public BooleanProperty mostrarPanelConfiguracionProperty() { return mostrarPanelConfiguracion; }
    public ReadOnlyBooleanProperty mostrarResumenFinalProperty() { return mostrarResumenFinal; }
    public ReadOnlyDoubleProperty factorVelocidadProperty() { return factorVelocidad; }

    public ReadOnlyObjectProperty<SnapshotTaller> snapshotActualProperty() { return snapshotActual; }
    public ReadOnlyObjectProperty<EstadisticasTaller> estadisticasFinalesProperty() { return estadisticasFinales; }
    public ReadOnlyIntegerProperty permisosBahiaLibresProperty() { return permisosBahiaLibres; }
    public ReadOnlyIntegerProperty capacidadBahiasProperty() { return capacidadBahias; }
    public ReadOnlyIntegerProperty vehiculosEnFilaBahiaProperty() { return vehiculosEnFilaBahia; }
    public ReadOnlyIntegerProperty ordenesDespachoProperty() { return ordenesDespacho; }
    public ReadOnlyIntegerProperty vehiculosAtendidosProperty() { return vehiculosAtendidos; }
    public ReadOnlyIntegerProperty totalVehiculosProperty() { return totalVehiculos; }
    public ReadOnlyDoubleProperty progresoOcupacionBahiasProperty() { return progresoOcupacionBahias; }
    public ReadOnlyDoubleProperty progresoOcupacionMecanicosProperty() { return progresoOcupacionMecanicos; }
    public ReadOnlyDoubleProperty progresoOcupacionAlmacenistasProperty() { return progresoOcupacionAlmacenistas; }
    public ReadOnlyStringProperty resumenMetricasVivoProperty() { return resumenMetricasVivo; }
    public ReadOnlyStringProperty resumenFinalTextoProperty() { return resumenFinalTexto; }
    public ObservableList<String> getEstadoActoresVivo() { return estadoActoresVivo; }
    public ObservableList<String> getBitacoraEventos() { return bitacoraEventos; }
}
