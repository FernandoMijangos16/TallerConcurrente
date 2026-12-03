package taller.view;

import com.almasb.fxgl.dsl.FXGL;
import com.almasb.fxgl.entity.Entity;
import java.util.ArrayList;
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
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import taller.model.EstadoAlmacenista;
import taller.model.EstadoMecanico;
import taller.model.EstadoVehiculo;
import taller.model.PedidoRefaccion;
import taller.model.RefaccionLista;
import taller.model.SnapshotTaller;
import taller.viewmodel.SimuladorViewModel;

/**
 * Escena gráfica en FXGL del Taller Mecánico Automotriz.
 * Representa visualmente los recursos compartidos (bahías con Semaphore, sala de despacho y
 * mostrador de refacciones con Monitor) y mueve las entidades FXGL según el estado del ViewModel.
 */
public class EscenaTallerFXGL {

    private final SimuladorViewModel viewModel;
    private final Pane capaEscenario = new Pane();

    // Contenedores dinámicos de recursos compartidos
    private final VBox contenedorBahias = new VBox(6);
    private final Label tituloSemaforoBahias = new Label();
    private final Label etiquetaFilaEntrada = new Label();
    private final Label etiquetaColaDespacho = new Label();
    private final HBox celdasPedidosMostrador = new HBox(6);
    private final HBox celdasEntregasMostrador = new HBox(6);
    private final Label subtituloPedidos = new Label();
    private final Label subtituloEntregas = new Label();

    // Coordenadas dinámicas de cada bahía para posicionar entidades FXGL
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

        // 1. Zona de Entrada y Fila de Espera (x = 16..202, y = 76..632)
        Pane tarjetaEntrada = crearTarjetaZona(16, 76, 186, 556, "1. ENTRADA Y FILA", "#38BDF8");
        etiquetaFilaEntrada.setText("En espera: 0");
        etiquetaFilaEntrada.setTextFill(Color.web("#BAE6FD"));
        etiquetaFilaEntrada.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 12));
        etiquetaFilaEntrada.setLayoutX(12);
        etiquetaFilaEntrada.setLayoutY(32);

        Group marcasCarril = new Group();
        for (int y = 78; y < 535; y += 34) {
            Line guion = new Line(93, y, 93, y + 16);
            guion.setStroke(Color.web("#334155"));
            guion.setStrokeWidth(2);
            marcasCarril.getChildren().add(guion);
        }
        tarjetaEntrada.getChildren().addAll(marcasCarril, etiquetaFilaEntrada);

        // 2. Zona de Bahías Hidráulicas — Semaphore(N, true) (x = 214..536, y = 76..632)
        Pane tarjetaBahias = crearTarjetaZona(214, 76, 322, 556, "2. BAHÍAS DE SERVICIO (SEMAPHORE)", "#22C55E");
        tituloSemaforoBahias.setText("Permisos libres: 3 / 3");
        tituloSemaforoBahias.setTextFill(Color.web("#86EFAC"));
        tituloSemaforoBahias.setFont(Font.font("SansSerif", FontWeight.BOLD, 12));
        tituloSemaforoBahias.setLayoutX(12);
        tituloSemaforoBahias.setLayoutY(30);

        contenedorBahias.setLayoutX(12);
        contenedorBahias.setLayoutY(54);
        contenedorBahias.setPrefWidth(298);
        tarjetaBahias.getChildren().addAll(tituloSemaforoBahias, contenedorBahias);

        // 3. Zona de Guardia / Despacho — Monitor Barbero Dormilón (x = 548..914, y = 76..298)
        Pane tarjetaDespacho = crearTarjetaZona(548, 76, 366, 222, "3. GUARDIA DE MECÁNICOS (BARBERO DORMILÓN)", "#A855F7");
        etiquetaColaDespacho.setText("Órdenes esperando mecánico: 0");
        etiquetaColaDespacho.setTextFill(Color.web("#E9D5FF"));
        etiquetaColaDespacho.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 12));
        etiquetaColaDespacho.setLayoutX(12);
        etiquetaColaDespacho.setLayoutY(30);

        Rectangle bancaDescanso = new Rectangle(340, 140, Color.web("#0F172A", 0.55));
        bancaDescanso.setArcWidth(12);
        bancaDescanso.setArcHeight(12);
        bancaDescanso.setStroke(Color.web("#475569"));
        bancaDescanso.setLayoutX(13);
        bancaDescanso.setLayoutY(58);
        tarjetaDespacho.getChildren().addAll(etiquetaColaDespacho, bancaDescanso);

        // 4. Mostrador y Bodega — Monitor Productor-Consumidor (x = 548..914, y = 310..632)
        Pane tarjetaMostrador = crearTarjetaZona(548, 310, 366, 322, "4. MOSTRADOR Y BODEGA (MONITOR)", "#F59E0B");

        subtituloPedidos.setText("Buffer de pedidos (Mecánico → Almacenista): 0/3");
        subtituloPedidos.setTextFill(Color.web("#FDE68A"));
        subtituloPedidos.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 11));
        subtituloPedidos.setLayoutX(12);
        subtituloPedidos.setLayoutY(30);

        celdasPedidosMostrador.setLayoutX(12);
        celdasPedidosMostrador.setLayoutY(50);

        subtituloEntregas.setText("Bandeja de entregas (Almacenista → Mecánico): 0/3");
        subtituloEntregas.setTextFill(Color.web("#A7F3D0"));
        subtituloEntregas.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 11));
        subtituloEntregas.setLayoutX(12);
        subtituloEntregas.setLayoutY(108);

        celdasEntregasMostrador.setLayoutX(12);
        celdasEntregasMostrador.setLayoutY(128);

        Pane zonaBodega = new Pane();
        zonaBodega.setLayoutX(12);
        zonaBodega.setLayoutY(188);
        zonaBodega.setPrefSize(342, 120);
        zonaBodega.setStyle("-fx-background-color: rgba(15, 23, 42, 0.65); -fx-background-radius: 8; "
                + "-fx-border-color: #475569; -fx-border-radius: 8;");
        Label lblEstantes = new Label("ESTANTERÍA DE REFACCIONES (Zona de Almacenistas)");
        lblEstantes.setTextFill(Color.web("#CBD5E1"));
        lblEstantes.setFont(Font.font("SansSerif", FontWeight.BOLD, 10.5));
        lblEstantes.setLayoutX(10);
        lblEstantes.setLayoutY(6);
        zonaBodega.getChildren().add(lblEstantes);

        tarjetaMostrador.getChildren().addAll(
                subtituloPedidos,
                celdasPedidosMostrador,
                subtituloEntregas,
                celdasEntregasMostrador,
                zonaBodega
        );

        // 5. Carril de Salida de Vehículos Atendidos (x = 16..914, y = 642..744)
        Pane tarjetaSalida = crearTarjetaZona(16, 642, 898, 102, "5. SALIDA DE VEHÍCULOS REPARADOS", "#10B981");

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
        lblTitulo.setFont(Font.font("SansSerif", FontWeight.BOLD, 11.5));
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

        // Actualizar encabezados de semáforo y colas
        tituloSemaforoBahias.setText(String.format(
                "Permisos libres: %d / %d  |  Ocupadas: %d",
                snap.permisosDisponiblesBahias(),
                snap.capacidadBahias(),
                snap.capacidadBahias() - snap.permisosDisponiblesBahias()
        ));
        etiquetaFilaEntrada.setText("En fila por bahía: " + snap.vehiculosEnFilaBahia());
        etiquetaColaDespacho.setText("Órdenes esperando mecánico: " + snap.ordenesEsperandoMecanico());

        renderizarTarjetasBahias(snap.bahias());
        renderizarBuffersMostrador(
                snap.capacidadMostrador(),
                snap.colaPedidosMostrador(),
                snap.bandejaEntregasMostrador()
        );
        sincronizarEntidadesVehiculos(snap.vehiculos(), vel);
        sincronizarEntidadesMecanicos(snap.mecanicos(), vel);
        sincronizarEntidadesAlmacenistas(snap.almacenistas(), vel);
    }

    private void renderizarTarjetasBahias(List<SnapshotTaller.VistaBahia> bahias) {
        contenedorBahias.getChildren().clear();
        coordYBahias.clear();

        int n = Math.max(1, bahias.size());
        double altoDisponible = 486.0;
        double altoCadaBahia = Math.max(50.0, Math.min(82.0, (altoDisponible - (n - 1) * 6.0) / n));

        double cursorY = 76 + 54;
        for (SnapshotTaller.VistaBahia b : bahias) {
            StackPane cajaBahia = new StackPane();
            cajaBahia.setPrefSize(298, altoCadaBahia);
            String colorBorde = b.ocupada() ? "#F59E0B" : "#22C55E";
            String colorFondo = b.ocupada() ? "rgba(245, 158, 11, 0.13)" : "rgba(34, 197, 94, 0.10)";
            cajaBahia.setStyle("-fx-background-color: " + colorFondo + "; -fx-background-radius: 8; "
                    + "-fx-border-color: " + colorBorde + "; -fx-border-width: 1.5; -fx-border-radius: 8;");

            VBox infoIzq = new VBox(2);
            infoIzq.setAlignment(Pos.CENTER_LEFT);
            infoIzq.setPadding(new Insets(4, 10, 4, 10));

            Label lblNombre = new Label("BAHÍA #" + (b.indice() + 1) + (b.ocupada() ? " · OCUPADA" : " · LIBRE"));
            lblNombre.setTextFill(Color.web(colorBorde));
            lblNombre.setFont(Font.font("SansSerif", FontWeight.BOLD, 11));

            String detalleTexto = b.ocupada()
                    ? "Vehículo V#" + b.idVehiculo()
                    + (b.idMecanico() != null ? " | Mecánico M#" + b.idMecanico() : " | Esperando mecánico")
                    : "Permiso disponible en Semaphore";
            Label lblDetalle = new Label(detalleTexto);
            lblDetalle.setTextFill(Color.web("#CBD5E1"));
            lblDetalle.setFont(Font.font("SansSerif", 10));

            infoIzq.getChildren().addAll(lblNombre, lblDetalle);
            cajaBahia.getChildren().add(infoIzq);
            contenedorBahias.getChildren().add(cajaBahia);

            coordYBahias.add(cursorY + (altoCadaBahia / 2.0) - 18.0);
            cursorY += altoCadaBahia + 6.0;
        }
    }

    private void renderizarBuffersMostrador(
            int capacidad,
            List<PedidoRefaccion> pedidos,
            List<RefaccionLista> entregas
    ) {
        subtituloPedidos.setText(String.format(
                "Buffer de pedidos (Mecánico → Almacenista): %d / %d", pedidos.size(), capacidad));
        subtituloEntregas.setText(String.format(
                "Bandeja de entregas (Almacenista → Mecánico): %d / %d", entregas.size(), capacidad));

        celdasPedidosMostrador.getChildren().clear();
        celdasEntregasMostrador.getChildren().clear();

        double anchoCelda = Math.max(30.0, Math.min(78.0, (342.0 - (capacidad - 1) * 6.0) / capacidad));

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

    private Region crearCeldaBuffer(double ancho, boolean ocupado, String texto, String colorActivo) {
        StackPane celda = new StackPane();
        celda.setPrefSize(ancho, 42);
        String bg = ocupado ? "rgba(245, 158, 11, 0.22)" : "rgba(15, 23, 42, 0.65)";
        if (ocupado && "#10B981".equals(colorActivo)) {
            bg = "rgba(16, 185, 129, 0.24)";
        }
        String borde = ocupado ? colorActivo : "#475569";
        celda.setStyle("-fx-background-color: " + bg + "; -fx-background-radius: 6; "
                + "-fx-border-color: " + borde + "; -fx-border-radius: 6;");

        Label lbl = new Label(texto);
        lbl.setTextFill(ocupado ? Color.WHITE : Color.web("#64748B"));
        lbl.setFont(Font.font("SansSerif", ocupado ? FontWeight.BOLD : FontWeight.NORMAL, 9.5));
        lbl.setWrapText(true);
        celda.getChildren().add(lbl);
        return celda;
    }

    private void sincronizarEntidadesVehiculos(List<SnapshotTaller.VistaVehiculo> vehiculos, double velocidad) {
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
                destX = 32 + col * 84;
                destY = 140 + Math.min(fila, 7) * 56;
                indiceEnFila++;
            } else if (v.estado() == EstadoVehiculo.ATENDIDO) {
                destX = Math.min(820, 40 + indiceAtendido * 88);
                destY = 676;
                indiceAtendido++;
            } else {
                int bahiaIdx = Math.max(0, Math.min(v.bahiaAsignada(), Math.max(0, coordYBahias.size() - 1)));
                destX = 372;
                destY = coordYBahias.isEmpty() ? 180 : coordYBahias.get(bahiaIdx);
            }

            Entity entidad = entidadesVehiculos.computeIfAbsent(v.id(), id -> crearEntidadActor(
                    ActorVisualComponent.FormaActor.VEHICULO, "V#" + id, 34, 108
            ));
            entidad.getComponent(ActorVisualComponent.class).actualizarDestinoYEstilo(
                    destX,
                    destY,
                    colorPorEstadoVehiculo(v.estado()),
                    etiquetaCortaVehiculo(v),
                    velocidad
            );
        }

        limpiarEntidadesObsoletas(entidadesVehiculos, presentes);
    }

    private void sincronizarEntidadesMecanicos(List<SnapshotTaller.VistaMecanico> mecanicos, double velocidad) {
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
                destX = 582 + col * 78;
                destY = 152 + fila * 58;
                idxDescanso++;
            } else if (m.estado() == EstadoMecanico.SOLICITANDO_REFACCION
                    || m.estado() == EstadoMecanico.ESPERANDO_REFACCION) {
                destX = 576 + (idxMostrador % 4) * 76;
                destY = 420;
                idxMostrador++;
            } else {
                int bahiaIdx = Math.max(0, Math.min(m.bahiaActual(), Math.max(0, coordYBahias.size() - 1)));
                destX = 468;
                destY = coordYBahias.isEmpty() ? 180 : coordYBahias.get(bahiaIdx) - 2;
            }

            Entity entidad = entidadesMecanicos.computeIfAbsent(m.id(), id -> crearEntidadActor(
                    ActorVisualComponent.FormaActor.MECANICO, "M#" + id, 590, 160
            ));
            String sub = m.vehiculoActual() > 0
                    ? m.estado().getEtiqueta() + " (V" + m.vehiculoActual() + ")"
                    : m.estado().getEtiqueta();
            entidad.getComponent(ActorVisualComponent.class).actualizarDestinoYEstilo(
                    destX,
                    destY,
                    colorPorEstadoMecanico(m.estado()),
                    sub,
                    velocidad
            );
        }

        limpiarEntidadesObsoletas(entidadesMecanicos, presentes);
    }

    private void sincronizarEntidadesAlmacenistas(List<SnapshotTaller.VistaAlmacenista> almacenistas, double velocidad) {
        Set<Integer> presentes = new HashSet<>();
        int idx = 0;

        for (SnapshotTaller.VistaAlmacenista a : almacenistas) {
            presentes.add(a.id());
            int col = idx % 4;
            int fila = idx / 4;
            double baseX = 586 + col * 80;
            double destX = baseX;
            double destY;

            if (a.estado() == EstadoAlmacenista.BUSCANDO_REFACCION) {
                destY = 548 + fila * 34;
            } else if (a.estado() == EstadoAlmacenista.ENTREGANDO_REFACCION) {
                destY = 472;
            } else {
                destY = 524 + fila * 34;
            }
            idx++;

            Entity entidad = entidadesAlmacenistas.computeIfAbsent(a.id(), id -> crearEntidadActor(
                    ActorVisualComponent.FormaActor.ALMACENISTA, "A#" + id, baseX, 530
            ));
            String sub = a.pedidoActual() > 0
                    ? a.estado().getEtiqueta() + " (P#" + a.pedidoActual() + ")"
                    : a.estado().getEtiqueta();
            entidad.getComponent(ActorVisualComponent.class).actualizarDestinoYEstilo(
                    destX,
                    destY,
                    colorPorEstadoAlmacenista(a.estado()),
                    sub,
                    velocidad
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
        return switch (v.estado()) {
            case LLEGANDO -> "Llegando";
            case ESPERANDO_BAHIA -> "Fila bahía";
            case ESPERANDO_MECANICO -> "Esp. mecánico";
            case EN_DIAGNOSTICO -> "Diagnóstico";
            case ESPERANDO_REFACCION -> "Esp. pieza";
            case EN_REPARACION -> "Reparando";
            case ATENDIDO -> "Listo ✓";
            case CANCELADO -> "Cancelado";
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
