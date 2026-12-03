package taller.view;

import com.almasb.fxgl.dsl.FXGL;
import com.almasb.fxgl.entity.Entity;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import taller.model.EstadoAlmacenista;
import taller.model.EstadoMecanico;
import taller.model.EstadoSimulacion;
import taller.model.EstadoVehiculo;
import taller.model.PedidoRefaccion;
import taller.model.RefaccionLista;
import taller.model.SnapshotTaller;
import taller.model.TipoRefaccion;
import taller.viewmodel.SimuladorViewModel;

/**
 * Escena gráfica en FXGL del Taller Mecánico Automotriz.
 * Distribuye zonas sin traslapes para apreciar a simple vista el estado de cada recurso compartido
 * y la tarea exacta en la que trabaja cada entidad concurrente.
 */
public class EscenaTallerFXGL {

    private final SimuladorViewModel viewModel;
    private final Pane capaEscenario = new Pane();

    // Contenedores dinámicos de recursos compartidos
    private final VBox contenedorBahias = new VBox(6);
    private final Label tituloSemaforoBahias = new Label();
    private final Label etiquetaFilaEntrada = new Label();
    private final Label etiquetaColaDespacho = new Label();
    private final HBox celdasPedidosMostrador = new HBox(5);
    private final HBox celdasEntregasMostrador = new HBox(5);
    private final HBox filaEstantesBodega = new HBox(4);
    private final Label subtituloPedidos = new Label();
    private final Label subtituloEntregas = new Label();
    private final Label etiquetaSalidaResumen = new Label();

    // Coordenadas dinámicas de cada bahía para posicionar entidades FXGL sin cubrir texto
    private final List<Double> coordYBahias = new ArrayList<>();

    // Entidades activas de FXGL indexadas por ID de actor
    private final Map<Integer, Entity> entidadesVehiculos = new HashMap<>();
    private final Map<Integer, Entity> entidadesMecanicos = new HashMap<>();
    private final Map<Integer, Entity> entidadesAlmacenistas = new HashMap<>();

    public EscenaTallerFXGL(SimuladorViewModel viewModel) {
        this.viewModel = viewModel;
        construirEscenarioBase();
        enlazarConViewModel();
    }

    public Pane getCapaEscenario() {
        return capaEscenario;
    }

    private void construirEscenarioBase() {
        capaEscenario.setPickOnBounds(false);

        // 1. Zona de Entrada y Fila FIFO (x = 16..196, y = 76..632)
        Pane tarjetaEntrada = crearTarjetaZona(16, 76, 180, 556, "1. ENTRADA Y FILA", "#38BDF8");
        etiquetaFilaEntrada.setText("En fila FIFO: 0");
        etiquetaFilaEntrada.setTextFill(Color.web("#BAE6FD"));
        etiquetaFilaEntrada.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 11.5));
        etiquetaFilaEntrada.setLayoutX(12);
        etiquetaFilaEntrada.setLayoutY(30);

        Group marcasCarril = new Group();
        for (int y = 70; y < 540; y += 34) {
            Line guion = new Line(90, y, 90, y + 16);
            guion.setStroke(Color.web("#334155"));
            guion.setStrokeWidth(2);
            marcasCarril.getChildren().add(guion);
        }
        tarjetaEntrada.getChildren().addAll(marcasCarril, etiquetaFilaEntrada);

        // 2. Zona de Bahías Hidráulicas — Semaphore(N, true) (x = 206..538, y = 76..632)
        Pane tarjetaBahias = crearTarjetaZona(206, 76, 332, 556, "2. BAHÍAS DE SERVICIO (SEMAPHORE)", "#22C55E");
        tituloSemaforoBahias.setText("Permisos libres: 3 / 3");
        tituloSemaforoBahias.setTextFill(Color.web("#86EFAC"));
        tituloSemaforoBahias.setFont(Font.font("SansSerif", FontWeight.BOLD, 11.5));
        tituloSemaforoBahias.setLayoutX(12);
        tituloSemaforoBahias.setLayoutY(30);

        contenedorBahias.setLayoutX(12);
        contenedorBahias.setLayoutY(54);
        contenedorBahias.setPrefWidth(308);
        tarjetaBahias.getChildren().addAll(tituloSemaforoBahias, contenedorBahias);

        // 3. Zona de Guardia / Despacho — Monitor Barbero Dormilón (x = 548..914, y = 76..264)
        Pane tarjetaDespacho = crearTarjetaZona(548, 76, 366, 188, "3. GUARDIA MECÁNICOS (BARBERO DORMILÓN)", "#A855F7");
        etiquetaColaDespacho.setText("Órdenes esperando: 0 | En descanso: 0");
        etiquetaColaDespacho.setTextFill(Color.web("#E9D5FF"));
        etiquetaColaDespacho.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 11.5));
        etiquetaColaDespacho.setLayoutX(12);
        etiquetaColaDespacho.setLayoutY(30);

        Rectangle bancaDescanso = new Rectangle(342, 122, Color.web("#0F172A", 0.55));
        bancaDescanso.setArcWidth(10);
        bancaDescanso.setArcHeight(10);
        bancaDescanso.setStroke(Color.web("#475569"));
        bancaDescanso.setLayoutX(12);
        bancaDescanso.setLayoutY(54);
        tarjetaDespacho.getChildren().addAll(etiquetaColaDespacho, bancaDescanso);

        // 4. Mostrador y Bodega — Monitor Productor-Consumidor (x = 548..914, y = 274..632)
        Pane tarjetaMostrador = crearTarjetaZona(548, 274, 366, 358, "4. MOSTRADOR Y BODEGA (MONITOR)", "#F59E0B");

        // Franja 4A: Ventanilla dedicada para mecánicos (sin tapar celdas de buffers)
        Pane carrilVentanilla = new Pane();
        carrilVentanilla.setLayoutX(12);
        carrilVentanilla.setLayoutY(28);
        carrilVentanilla.setPrefSize(342, 54);
        carrilVentanilla.setStyle("-fx-background-color: rgba(15, 23, 42, 0.55); -fx-background-radius: 7; "
                + "-fx-border-color: #334155; -fx-border-radius: 7;");
        Label lblVentanilla = new Label("Ventanilla de atención a mecánicos");
        lblVentanilla.setTextFill(Color.web("#94A3B8"));
        lblVentanilla.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 9.5));
        lblVentanilla.setLayoutX(8);
        lblVentanilla.setLayoutY(3);
        carrilVentanilla.getChildren().add(lblVentanilla);

        // Franja 4B: Buffer de pedidos
        subtituloPedidos.setText("Pedidos (M→A): 0/3");
        subtituloPedidos.setTextFill(Color.web("#FDE68A"));
        subtituloPedidos.setFont(Font.font("SansSerif", FontWeight.BOLD, 10.5));
        subtituloPedidos.setLayoutX(12);
        subtituloPedidos.setLayoutY(86);

        celdasPedidosMostrador.setLayoutX(12);
        celdasPedidosMostrador.setLayoutY(104);

        // Franja 4C: Bandeja de entregas
        subtituloEntregas.setText("Entregas (A→M): 0/3");
        subtituloEntregas.setTextFill(Color.web("#A7F3D0"));
        subtituloEntregas.setFont(Font.font("SansSerif", FontWeight.BOLD, 10.5));
        subtituloEntregas.setLayoutX(12);
        subtituloEntregas.setLayoutY(150);

        celdasEntregasMostrador.setLayoutX(12);
        celdasEntregasMostrador.setLayoutY(168);

        // Franja 4D: Bodega dividida en Mesa de Despacho + 5 Estantes por TipoRefaccion
        Pane mesaAlmacen = new Pane();
        mesaAlmacen.setLayoutX(12);
        mesaAlmacen.setLayoutY(216);
        mesaAlmacen.setPrefSize(92, 130);
        mesaAlmacen.setStyle("-fx-background-color: rgba(15, 23, 42, 0.65); -fx-background-radius: 8; "
                + "-fx-border-color: #475569; -fx-border-radius: 8;");
        Label lblMesa = new Label("Puesto\nAlmacén");
        lblMesa.setTextFill(Color.web("#94A3B8"));
        lblMesa.setFont(Font.font("SansSerif", FontWeight.BOLD, 9.5));
        lblMesa.setLayoutX(8);
        lblMesa.setLayoutY(5);
        mesaAlmacen.getChildren().add(lblMesa);

        Pane panelEstantes = new Pane();
        panelEstantes.setLayoutX(110);
        panelEstantes.setLayoutY(216);
        panelEstantes.setPrefSize(244, 130);
        panelEstantes.setStyle("-fx-background-color: rgba(15, 23, 42, 0.65); -fx-background-radius: 8; "
                + "-fx-border-color: #475569; -fx-border-radius: 8;");
        Label lblRacks = new Label("ESTANTES DE BODEGA POR PIEZA");
        lblRacks.setTextFill(Color.web("#CBD5E1"));
        lblRacks.setFont(Font.font("SansSerif", FontWeight.BOLD, 9.5));
        lblRacks.setLayoutX(8);
        lblRacks.setLayoutY(5);

        filaEstantesBodega.setLayoutX(6);
        filaEstantesBodega.setLayoutY(24);
        panelEstantes.getChildren().addAll(lblRacks, filaEstantesBodega);

        tarjetaMostrador.getChildren().addAll(
                carrilVentanilla,
                subtituloPedidos,
                celdasPedidosMostrador,
                subtituloEntregas,
                celdasEntregasMostrador,
                mesaAlmacen,
                panelEstantes
        );

        // 5. Carril de Salida de Vehículos Atendidos (x = 16..914, y = 642..744)
        Pane tarjetaSalida = crearTarjetaZona(16, 642, 898, 102, "5. SALIDA DE VEHÍCULOS ENTREGADOS", "#10B981");
        etiquetaSalidaResumen.setText("Completados: 0");
        etiquetaSalidaResumen.setTextFill(Color.web("#A7F3D0"));
        etiquetaSalidaResumen.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 11));
        etiquetaSalidaResumen.setLayoutX(285);
        etiquetaSalidaResumen.setLayoutY(8);
        tarjetaSalida.getChildren().add(etiquetaSalidaResumen);

        capaEscenario.getChildren().addAll(
                tarjetaEntrada,
                tarjetaBahias,
                tarjetaDespacho,
                tarjetaMostrador,
                tarjetaSalida
        );
    }

    private Pane crearTarjetaZona(double x, double y, double w, double h, String titulo, String colorAcento) {
        Pane panel = new Pane();
        panel.setLayoutX(x);
        panel.setLayoutY(y);
        panel.setPrefSize(w, h);
        panel.setStyle("-fx-background-color: #1E293B; -fx-background-radius: 10; "
                + "-fx-border-color: " + colorAcento + "; -fx-border-width: 1.4; -fx-border-radius: 10;");

        Label lblTitulo = new Label(titulo);
        lblTitulo.setTextFill(Color.web(colorAcento));
        lblTitulo.setFont(Font.font("SansSerif", FontWeight.BOLD, 11));
        lblTitulo.setLayoutX(12);
        lblTitulo.setLayoutY(8);
        panel.getChildren().add(lblTitulo);
        return panel;
    }

    private void enlazarConViewModel() {
        viewModel.snapshotActualProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo != null) {
                renderizarSnapshot(nuevo);
            }
        });
        SnapshotTaller inicial = viewModel.snapshotActualProperty().get();
        if (inicial != null) {
            renderizarSnapshot(inicial);
        }
    }

    private void renderizarSnapshot(SnapshotTaller snap) {
        double vel = snap.factorVelocidad();
        boolean pausada = snap.estadoSimulacion() == EstadoSimulacion.PAUSADA;

        long enDescanso = snap.mecanicos().stream()
                .filter(m -> m.estado() == EstadoMecanico.DESCANSANDO)
                .count();

        tituloSemaforoBahias.setText(String.format(
                "Permisos libres: %d / %d  |  Ocupadas: %d",
                snap.permisosDisponiblesBahias(),
                snap.capacidadBahias(),
                snap.capacidadBahias() - snap.permisosDisponiblesBahias()
        ));
        etiquetaFilaEntrada.setText("En fila FIFO: " + snap.vehiculosEnFilaBahia());
        etiquetaColaDespacho.setText(String.format(
                "Órdenes esperando: %d  |  Mecánicos en guardia: %d",
                snap.ordenesEsperandoMecanico(), enDescanso
        ));
        etiquetaSalidaResumen.setText(String.format(
                "Reparados: %d / %d",
                snap.estadisticas().vehiculosAtendidos(),
                snap.estadisticas().totalVehiculosConfigurados()
        ));

        renderizarTarjetasBahias(snap.bahias());
        renderizarBuffersMostrador(snap);
        renderizarEstantesBodega(snap.almacenistas());
        sincronizarEntidadesVehiculos(snap.vehiculos(), vel, pausada);
        sincronizarEntidadesMecanicos(snap.mecanicos(), vel, pausada);
        sincronizarEntidadesAlmacenistas(snap.almacenistas(), vel, pausada);
    }

    private void renderizarTarjetasBahias(List<SnapshotTaller.VistaBahia> bahias) {
        contenedorBahias.getChildren().clear();
        coordYBahias.clear();

        int n = Math.max(1, bahias.size());
        double altoDisponible = 486.0;
        double altoCadaBahia = Math.max(52.0, Math.min(86.0, (altoDisponible - (n - 1) * 6.0) / n));

        double cursorY = 76 + 54;
        for (SnapshotTaller.VistaBahia b : bahias) {
            HBox cajaBahia = new HBox(6);
            cajaBahia.setPrefSize(308, altoCadaBahia);
            cajaBahia.setAlignment(Pos.CENTER_LEFT);
            cajaBahia.setPadding(new Insets(4, 6, 4, 8));

            String colorBorde = b.ocupada() ? "#F59E0B" : "#22C55E";
            String colorFondo = b.ocupada() ? "rgba(245, 158, 11, 0.12)" : "rgba(34, 197, 94, 0.09)";
            cajaBahia.setStyle("-fx-background-color: " + colorFondo + "; -fx-background-radius: 8; "
                    + "-fx-border-color: " + colorBorde + "; -fx-border-width: 1.5; -fx-border-radius: 8;");

            // Columna izquierda fija para información textual (libre de superposición con entidades)
            VBox infoIzq = new VBox(1.5);
            infoIzq.setPrefWidth(146);
            infoIzq.setMinWidth(146);
            infoIzq.setMaxWidth(146);
            infoIzq.setAlignment(Pos.CENTER_LEFT);

            Label lblNombre = new Label("BAHÍA #" + (b.indice() + 1) + (b.ocupada() ? " · OCUPADA" : " · LIBRE"));
            lblNombre.setTextFill(Color.web(colorBorde));
            lblNombre.setFont(Font.font("SansSerif", FontWeight.BOLD, 10.5));

            String textoVeh = b.ocupada()
                    ? "V#" + b.idVehiculo()
                    + (b.fallaVehiculo() != null ? " · " + b.fallaVehiculo().getNombreCorto() : "")
                    : "Permiso disponible";
            Label lblVeh = new Label(textoVeh);
            lblVeh.setTextFill(Color.web("#F1F5F9"));
            lblVeh.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 10));

            String textoFase = b.ocupada()
                    ? (b.estadoVehiculo() != null ? b.estadoVehiculo().getEtiqueta() : "En bahía")
                    + (b.idMecanico() != null ? " (M#" + b.idMecanico() + ")" : "")
                    : "Cajón hidráulico listo";
            Label lblFase = new Label(textoFase);
            lblFase.setTextFill(Color.web("#94A3B8"));
            lblFase.setFont(Font.font("SansSerif", 9.2));

            infoIzq.getChildren().addAll(lblNombre, lblVeh, lblFase);

            // Cajón derecho dedicado donde se estaciona la entidad Vehículo junto al Mecánico
            StackPane cajonFisico = new StackPane();
            HBox.setHgrow(cajonFisico, Priority.ALWAYS);
            cajonFisico.setMaxHeight(Double.MAX_VALUE);
            cajonFisico.setStyle("-fx-background-color: rgba(15, 23, 42, 0.55); -fx-background-radius: 6; "
                    + "-fx-border-color: #334155; -fx-border-style: segments(4, 4); -fx-border-radius: 6;");
            if (!b.ocupada()) {
                Label lblLibre = new Label("LIBRE");
                lblLibre.setTextFill(Color.web("#334155"));
                lblLibre.setFont(Font.font("SansSerif", FontWeight.BOLD, 10));
                cajonFisico.getChildren().add(lblLibre);
            }

            cajaBahia.getChildren().addAll(infoIzq, cajonFisico);
            contenedorBahias.getChildren().add(cajaBahia);

            coordYBahias.add(cursorY + (altoCadaBahia / 2.0) - 18.0);
            cursorY += altoCadaBahia + 6.0;
        }
    }

    private void renderizarBuffersMostrador(SnapshotTaller snap) {
        int capacidad = snap.capacidadMostrador();
        List<PedidoRefaccion> pedidos = snap.colaPedidosMostrador();
        List<RefaccionLista> entregas = snap.bandejaEntregasMostrador();

        String extraPed = snap.mecanicosBloqueadosMostrador() > 0
                ? "  |  LLENO (" + snap.mecanicosBloqueadosMostrador() + " mec. esperando hueco)"
                : (snap.almacenistasEsperandoPedido() > 0
                        ? "  |  " + snap.almacenistasEsperandoPedido() + " alm. esperando pedido"
                        : "");
        subtituloPedidos.setText(String.format(
                "Cola de pedidos (M→A): %d/%d%s", pedidos.size(), capacidad, extraPed));

        String extraEnt = snap.mecanicosEsperandoEntrega() > 0
                ? "  |  " + snap.mecanicosEsperandoEntrega() + " mec. esperando su pieza"
                : "";
        subtituloEntregas.setText(String.format(
                "Bandeja de entregas (A→M): %d/%d%s", entregas.size(), capacidad, extraEnt));

        celdasPedidosMostrador.getChildren().clear();
        celdasEntregasMostrador.getChildren().clear();

        double anchoCelda = Math.max(29.0, Math.min(78.0, (342.0 - (capacidad - 1) * 5.0) / capacidad));

        for (int i = 0; i < capacidad; i++) {
            boolean ocupado = i < pedidos.size();
            String txt = ocupado ? pedidos.get(i).etiquetaCorta() : "Vacío";
            celdasPedidosMostrador.getChildren().add(crearCeldaBuffer(anchoCelda, ocupado, txt, "#F59E0B"));
        }

        for (int i = 0; i < capacidad; i++) {
            boolean ocupado = i < entregas.size();
            String txt = ocupado ? entregas.get(i).etiquetaCorta() : "Vacío";
            celdasEntregasMostrador.getChildren().add(crearCeldaBuffer(anchoCelda, ocupado, txt, "#10B981"));
        }
    }

    private void renderizarEstantesBodega(List<SnapshotTaller.VistaAlmacenista> almacenistas) {
        Set<TipoRefaccion> enBusqueda = EnumSet.noneOf(TipoRefaccion.class);
        for (SnapshotTaller.VistaAlmacenista a : almacenistas) {
            if (a.estado() == EstadoAlmacenista.BUSCANDO_REFACCION && a.refaccionActual() != null) {
                enBusqueda.add(a.refaccionActual());
            }
        }

        filaEstantesBodega.getChildren().clear();
        for (TipoRefaccion tipo : TipoRefaccion.values()) {
            boolean activo = enBusqueda.contains(tipo);
            VBox estante = new VBox(2);
            estante.setPrefSize(43, 98);
            estante.setAlignment(Pos.TOP_CENTER);
            estante.setPadding(new Insets(5, 2, 4, 2));
            String borde = activo ? "#FACC15" : "#475569";
            String bg = activo ? "rgba(234, 179, 8, 0.22)" : "rgba(30, 41, 59, 0.75)";
            estante.setStyle("-fx-background-color: " + bg + "; -fx-background-radius: 6; "
                    + "-fx-border-color: " + borde + "; -fx-border-width: " + (activo ? "1.6" : "1.0")
                    + "; -fx-border-radius: 6;");

            Label lblTipo = new Label(tipo.getNombreCorto());
            lblTipo.setTextFill(activo ? Color.web("#FEF08A") : Color.web("#CBD5E1"));
            lblTipo.setFont(Font.font("SansSerif", FontWeight.BOLD, 8.8));
            estante.getChildren().add(lblTipo);
            filaEstantesBodega.getChildren().add(estante);
        }
    }

    private Region crearCeldaBuffer(double ancho, boolean ocupado, String texto, String colorActivo) {
        StackPane celda = new StackPane();
        celda.setPrefSize(ancho, 38);
        String bg = ocupado ? "rgba(245, 158, 11, 0.24)" : "rgba(15, 23, 42, 0.65)";
        if (ocupado && "#10B981".equals(colorActivo)) {
            bg = "rgba(16, 185, 129, 0.24)";
        }
        String borde = ocupado ? colorActivo : "#475569";
        celda.setStyle("-fx-background-color: " + bg + "; -fx-background-radius: 6; "
                + "-fx-border-color: " + borde + "; -fx-border-radius: 6;");

        Label lbl = new Label(texto);
        lbl.setTextFill(ocupado ? Color.WHITE : Color.web("#64748B"));
        lbl.setFont(Font.font("SansSerif", ocupado ? FontWeight.BOLD : FontWeight.NORMAL, 8.8));
        lbl.setTextAlignment(TextAlignment.CENTER);
        lbl.setAlignment(Pos.CENTER);
        lbl.setWrapText(true);
        celda.getChildren().add(lbl);
        return celda;
    }

    private void sincronizarEntidadesVehiculos(
            List<SnapshotTaller.VistaVehiculo> vehiculos,
            double velocidad,
            boolean pausada
    ) {
        Set<Integer> presentes = new HashSet<>();
        int indiceEnFila = 0;
        int indiceAtendido = 0;

        List<Integer> idsAtendidosRecientes = vehiculos.stream()
                .filter(v -> v.estado() == EstadoVehiculo.ATENDIDO)
                .map(SnapshotTaller.VistaVehiculo::id)
                .toList();
        int saltarAntiguos = Math.max(0, idsAtendidosRecientes.size() - 9);

        for (SnapshotTaller.VistaVehiculo v : vehiculos) {
            if (v.estado() == EstadoVehiculo.CANCELADO) {
                continue;
            }
            if (v.estado() == EstadoVehiculo.ATENDIDO
                    && idsAtendidosRecientes.indexOf(v.id()) < saltarAntiguos) {
                continue;
            }
            presentes.add(v.id());

            double destX;
            double destY;
            if (v.estado() == EstadoVehiculo.LLEGANDO || v.estado() == EstadoVehiculo.ESPERANDO_BAHIA) {
                int col = indiceEnFila % 2;
                int fila = indiceEnFila / 2;
                destX = 24 + col * 84;
                destY = 136 + Math.min(fila, 8) * 54;
                indiceEnFila++;
            } else if (v.estado() == EstadoVehiculo.ATENDIDO) {
                destX = Math.min(820, 34 + indiceAtendido * 92);
                destY = 674;
                indiceAtendido++;
            } else {
                int bahiaIdx = Math.max(0, Math.min(v.bahiaAsignada(), Math.max(0, coordYBahias.size() - 1)));
                destX = 376;
                destY = coordYBahias.isEmpty() ? 180 : coordYBahias.get(bahiaIdx);
            }

            Entity entidad = entidadesVehiculos.computeIfAbsent(v.id(), id -> crearEntidadActor(
                    ActorVisualComponent.FormaActor.VEHICULO, "V#" + id, 28, 108
            ));
            entidad.getComponent(ActorVisualComponent.class).actualizarDestinoYEstilo(
                    destX,
                    destY,
                    colorPorEstadoVehiculo(v.estado()),
                    etiquetaCortaVehiculo(v),
                    velocidad,
                    pausada
            );
        }

        limpiarEntidadesObsoletas(entidadesVehiculos, presentes);
    }

    private void sincronizarEntidadesMecanicos(
            List<SnapshotTaller.VistaMecanico> mecanicos,
            double velocidad,
            boolean pausada
    ) {
        Set<Integer> presentes = new HashSet<>();
        int idxDescanso = 0;
        int idxMostrador = 0;

        for (SnapshotTaller.VistaMecanico m : mecanicos) {
            presentes.add(m.id());
            double destX;
            double destY;

            if (m.estado() == EstadoMecanico.DESCANSANDO || m.estado() == EstadoMecanico.FINALIZADO) {
                int col = idxDescanso % 4;
                int fila = idxDescanso / 4;
                destX = 576 + col * 82;
                destY = 138 + Math.min(fila, 1) * 54;
                idxDescanso++;
            } else if (m.estado() == EstadoMecanico.SOLICITANDO_REFACCION
                    || m.estado() == EstadoMecanico.ESPERANDO_REFACCION) {
                destX = 574 + (idxMostrador % 4) * 82;
                destY = 306;
                idxMostrador++;
            } else {
                int bahiaIdx = Math.max(0, Math.min(m.bahiaActual(), Math.max(0, coordYBahias.size() - 1)));
                destX = 462;
                destY = coordYBahias.isEmpty() ? 180 : coordYBahias.get(bahiaIdx);
            }

            Entity entidad = entidadesMecanicos.computeIfAbsent(m.id(), id -> crearEntidadActor(
                    ActorVisualComponent.FormaActor.MECANICO, "M#" + id, 580, 145
            ));
            entidad.getComponent(ActorVisualComponent.class).actualizarDestinoYEstilo(
                    destX,
                    destY,
                    colorPorEstadoMecanico(m.estado()),
                    etiquetaCortaMecanico(m),
                    velocidad,
                    pausada
            );
        }

        limpiarEntidadesObsoletas(entidadesMecanicos, presentes);
    }

    private void sincronizarEntidadesAlmacenistas(
            List<SnapshotTaller.VistaAlmacenista> almacenistas,
            double velocidad,
            boolean pausada
    ) {
        Set<Integer> presentes = new HashSet<>();
        int idxEspera = 0;
        int idxEntrega = 0;

        for (SnapshotTaller.VistaAlmacenista a : almacenistas) {
            presentes.add(a.id());
            double destX;
            double destY;

            if (a.estado() == EstadoAlmacenista.BUSCANDO_REFACCION && a.refaccionActual() != null) {
                int rackIdx = a.refaccionActual().ordinal();
                destX = 668 + rackIdx * 47;
                destY = 548 + ((a.id() - 1) % 2) * 26;
            } else if (a.estado() == EstadoAlmacenista.ENTREGANDO_REFACCION) {
                destX = 576 + (idxEntrega % 2) * 38;
                destY = 502;
                idxEntrega++;
            } else {
                destX = 572 + (idxEspera % 2) * 38;
                destY = 546 + (idxEspera / 2) * 36;
                idxEspera++;
            }

            Entity entidad = entidadesAlmacenistas.computeIfAbsent(a.id(), id -> crearEntidadActor(
                    ActorVisualComponent.FormaActor.ALMACENISTA, "A#" + id, 576, 548
            ));
            entidad.getComponent(ActorVisualComponent.class).actualizarDestinoYEstilo(
                    destX,
                    destY,
                    colorPorEstadoAlmacenista(a.estado()),
                    etiquetaCortaAlmacenista(a),
                    velocidad,
                    pausada
            );
        }

        limpiarEntidadesObsoletas(entidadesAlmacenistas, presentes);
    }

    private Entity crearEntidadActor(
            ActorVisualComponent.FormaActor forma,
            String codigo,
            double xInicial,
            double yInicial
    ) {
        ActorVisualComponent comp = new ActorVisualComponent(forma, codigo, xInicial, yInicial);
        return FXGL.entityBuilder()
                .at(xInicial, yInicial)
                .view(comp.crearNodoGrafico())
                .with(comp)
                .zIndex(50)
                .buildAndAttach();
    }

    private void limpiarEntidadesObsoletas(Map<Integer, Entity> mapa, Set<Integer> vigentes) {
        List<Integer> eliminar = mapa.keySet().stream()
                .filter(id -> !vigentes.contains(id))
                .toList();
        for (Integer id : eliminar) {
            Entity e = mapa.remove(id);
            if (e != null && e.isActive()) {
                e.removeFromWorld();
            }
        }
    }

    private Color colorPorEstadoVehiculo(EstadoVehiculo estado) {
        return switch (estado) {
            case LLEGANDO, ESPERANDO_BAHIA -> Color.web("#0284C7");
            case ESPERANDO_MECANICO -> Color.web("#D97706");
            case EN_DIAGNOSTICO -> Color.web("#9333EA");
            case ESPERANDO_REFACCION -> Color.web("#EA580C");
            case EN_REPARACION -> Color.web("#0D9488");
            case ATENDIDO -> Color.web("#16A34A");
            case CANCELADO -> Color.web("#64748B");
        };
    }

    private String etiquetaCortaVehiculo(SnapshotTaller.VistaVehiculo v) {
        String pieza = v.tipoRefaccion() != null ? v.tipoRefaccion().getNombreCorto() : "";
        return switch (v.estado()) {
            case LLEGANDO -> "Llegando · " + pieza;
            case ESPERANDO_BAHIA -> "Fila · " + pieza;
            case ESPERANDO_MECANICO -> "Esp. mecánico";
            case EN_DIAGNOSTICO -> "Diagn. " + pieza;
            case ESPERANDO_REFACCION -> "Esp. " + pieza;
            case EN_REPARACION -> "Inst. " + pieza;
            case ATENDIDO -> "Listo · " + pieza;
            case CANCELADO -> "Cancelado";
        };
    }

    private String etiquetaCortaMecanico(SnapshotTaller.VistaMecanico m) {
        String pieza = m.refaccionSolicitada() != null ? m.refaccionSolicitada().getNombreCorto() : "";
        return switch (m.estado()) {
            case DESCANSANDO -> "En guardia";
            case DIAGNOSTICANDO -> "Diagn. V#" + m.vehiculoActual();
            case SOLICITANDO_REFACCION -> "Pide " + pieza;
            case ESPERANDO_REFACCION -> "Esp. P#" + m.pedidoActual();
            case REPARANDO -> "Repara V#" + m.vehiculoActual();
            case FINALIZADO -> "Cerrado";
        };
    }

    private String etiquetaCortaAlmacenista(SnapshotTaller.VistaAlmacenista a) {
        String pieza = a.refaccionActual() != null ? a.refaccionActual().getNombreCorto() : "";
        return switch (a.estado()) {
            case ESPERANDO_PEDIDO -> "Esp. pedido";
            case BUSCANDO_REFACCION -> "P#" + a.pedidoActual() + " " + pieza;
            case ENTREGANDO_REFACCION -> "R#" + a.pedidoActual() + "→M" + a.mecanicoDestino();
            case FINALIZADO -> "Cerrado";
        };
    }

    private Color colorPorEstadoMecanico(EstadoMecanico estado) {
        return switch (estado) {
            case DESCANSANDO, FINALIZADO -> Color.web("#475569");
            case DIAGNOSTICANDO -> Color.web("#9333EA");
            case SOLICITANDO_REFACCION, ESPERANDO_REFACCION -> Color.web("#EA580C");
            case REPARANDO -> Color.web("#059669");
        };
    }

    private Color colorPorEstadoAlmacenista(EstadoAlmacenista estado) {
        return switch (estado) {
            case ESPERANDO_PEDIDO, FINALIZADO -> Color.web("#4F46E5");
            case BUSCANDO_REFACCION -> Color.web("#CA8A04");
            case ENTREGANDO_REFACCION -> Color.web("#16A34A");
        };
    }
}
