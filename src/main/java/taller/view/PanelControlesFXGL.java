package taller.view;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import taller.viewmodel.SimuladorViewModel;

/**
 * Capa de controles de interfaz sobre FXGL.
 * Enlaza propiedades observables de SimuladorViewModel (bindings JavaFX) e invoca sus comandos
 * para configurar parámetros validados, iniciar, pausar/reanudar, cambiar velocidad y detener.
 */
public class PanelControlesFXGL {

    private final SimuladorViewModel viewModel;
    private final Pane capaControles = new Pane();

    public PanelControlesFXGL(SimuladorViewModel viewModel) {
        this.viewModel = viewModel;
        capaControles.setPickOnBounds(false);
        capaControles.getChildren().addAll(
                crearBarraSuperior(),
                crearPanelLateralDerecho(),
                crearOverlayConfiguracion(),
                crearModalResumenFinal()
        );
    }

    public Pane getCapaControles() {
        return capaControles;
    }

    private HBox crearBarraSuperior() {
        HBox barra = new HBox(8);
        barra.setLayoutX(16);
        barra.setLayoutY(12);
        barra.setPrefSize(1248, 52);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.setPadding(new Insets(8, 14, 8, 14));
        barra.setStyle("-fx-background-color: #1E293B; -fx-background-radius: 10; "
                + "-fx-border-color: #334155; -fx-border-radius: 10;");

        Label lblTitulo = new Label("TALLER MECÁNICO CONCURRENTE");
        lblTitulo.setTextFill(Color.WHITE);
        lblTitulo.setFont(Font.font("SansSerif", FontWeight.BOLD, 13.5));

        Label badgeEstado = new Label();
        badgeEstado.textProperty().bind(viewModel.textoEstadoProperty());
        badgeEstado.setTextFill(Color.web("#38BDF8"));
        badgeEstado.setFont(Font.font("SansSerif", FontWeight.BOLD, 11.5));
        badgeEstado.setPadding(new Insets(4, 9, 4, 9));
        badgeEstado.setStyle("-fx-background-color: #0F172A; -fx-background-radius: 14; "
                + "-fx-border-color: #38BDF8; -fx-border-radius: 14;");

        Label badgeHilos = new Label();
        badgeHilos.textProperty().bind(Bindings.format("Hilos vivos: %d", viewModel.hilosActivosProperty()));
        badgeHilos.setTextFill(Color.web("#A7F3D0"));
        badgeHilos.setFont(Font.font("Monospaced", FontWeight.BOLD, 11));
        badgeHilos.setPadding(new Insets(4, 8, 4, 8));
        badgeHilos.setStyle("-fx-background-color: #0F172A; -fx-background-radius: 14; "
                + "-fx-border-color: #10B981; -fx-border-radius: 14;");

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        Button btnConfig = estilizarBoton("Parámetros", "#475569");
        btnConfig.disableProperty().bind(viewModel.puedeIniciarProperty().not());
        btnConfig.setOnAction(e -> viewModel.abrirPanelConfiguracion());

        Button btnResumen = estilizarBoton("Estadísticas", "#0284C7");
        btnResumen.disableProperty().bind(viewModel.tieneResumenDisponibleProperty().not());
        btnResumen.setOnAction(e -> viewModel.mostrarResumenEstadistico());

        Button btnIniciar = estilizarBoton("▶ Iniciar", "#16A34A");
        btnIniciar.disableProperty().bind(viewModel.puedeIniciarProperty().not());
        btnIniciar.setOnAction(e -> viewModel.iniciarSimulacion());

        Button btnPausa = estilizarBoton("⏸ Pausar", "#D97706");
        btnPausa.disableProperty().bind(viewModel.puedePausarProperty().not());
        btnPausa.textProperty().bind(Bindings.when(viewModel.enPausaProperty())
                .then("▶ Reanudar")
                .otherwise("⏸ Pausar"));
        btnPausa.setOnAction(e -> viewModel.alternarPausa());

        Button btnDetener = estilizarBoton("⏹ Detener", "#DC2626");
        btnDetener.disableProperty().bind(viewModel.puedeDetenerProperty().not());
        btnDetener.setOnAction(e -> viewModel.detenerSimulacion());

        Label lblVel = new Label("Vel:");
        lblVel.setTextFill(Color.web("#CBD5E1"));
        lblVel.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 11.5));

        HBox grupoVelocidad = new HBox(4,
                crearBotonVelocidad("0.5×", 0.5),
                crearBotonVelocidad("1×", 1.0),
                crearBotonVelocidad("2×", 2.0),
                crearBotonVelocidad("4×", 4.0)
        );
        grupoVelocidad.setAlignment(Pos.CENTER_LEFT);

        barra.getChildren().addAll(
                lblTitulo,
                badgeEstado,
                badgeHilos,
                espaciador,
                btnConfig,
                btnResumen,
                btnIniciar,
                btnPausa,
                btnDetener,
                new Separator(),
                lblVel,
                grupoVelocidad
        );
        return barra;
    }

    private Button crearBotonVelocidad(String texto, double factor) {
        Button btn = new Button(texto);
        btn.setFont(Font.font("SansSerif", FontWeight.BOLD, 11));
        btn.setOnAction(e -> viewModel.cambiarVelocidad(factor));
        actualizarEstiloVelocidad(btn, Math.abs(viewModel.factorVelocidadProperty().get() - factor) < 0.05);
        viewModel.factorVelocidadProperty().addListener((obs, ant, nuevo) ->
                actualizarEstiloVelocidad(btn, Math.abs(nuevo.doubleValue() - factor) < 0.05)
        );
        return btn;
    }

    private void actualizarEstiloVelocidad(Button btn, boolean activo) {
        if (activo) {
            btn.setStyle("-fx-background-color: #0284C7; -fx-text-fill: white; "
                    + "-fx-background-radius: 6; -fx-cursor: hand;");
        } else {
            btn.setStyle("-fx-background-color: #0F172A; -fx-text-fill: #94A3B8; "
                    + "-fx-border-color: #334155; -fx-border-radius: 6; -fx-background-radius: 6; -fx-cursor: hand;");
        }
    }

    private VBox crearPanelLateralDerecho() {
        VBox panel = new VBox(8);
        panel.setLayoutX(926);
        panel.setLayoutY(76);
        panel.setPrefSize(338, 668);
        panel.setPadding(new Insets(10));
        panel.setStyle("-fx-background-color: #1E293B; -fx-background-radius: 10; "
                + "-fx-border-color: #334155; -fx-border-radius: 10;");

        Label lblMetricasTitulo = new Label("MÉTRICAS Y OCUPACIÓN DE RECURSOS");
        lblMetricasTitulo.setTextFill(Color.web("#38BDF8"));
        lblMetricasTitulo.setFont(Font.font("SansSerif", FontWeight.BOLD, 11.5));

        Label lblMetricasCuerpo = new Label();
        lblMetricasCuerpo.textProperty().bind(viewModel.resumenMetricasVivoProperty());
        lblMetricasCuerpo.setTextFill(Color.web("#E2E8F0"));
        lblMetricasCuerpo.setFont(Font.font("Monospaced", 10.6));
        lblMetricasCuerpo.setWrapText(true);
        lblMetricasCuerpo.setPadding(new Insets(6, 8, 6, 8));
        lblMetricasCuerpo.setMaxWidth(Double.MAX_VALUE);
        lblMetricasCuerpo.setStyle("-fx-background-color: #0F172A; -fx-background-radius: 7;");

        VBox cajaBarras = new VBox(4,
                crearFilaOcupacion("Bahías (Semaphore)", viewModel.progresoOcupacionBahiasProperty(), "#22C55E"),
                crearFilaOcupacion("Mecánicos", viewModel.progresoOcupacionMecanicosProperty(), "#A855F7"),
                crearFilaOcupacion("Almacenistas", viewModel.progresoOcupacionAlmacenistasProperty(), "#F59E0B")
        );
        cajaBarras.setPadding(new Insets(6, 8, 6, 8));
        cajaBarras.setStyle("-fx-background-color: #0F172A; -fx-background-radius: 7;");

        Label lblActoresTitulo = new Label("¿EN QUÉ TRABAJA CADA ACTOR?");
        lblActoresTitulo.setTextFill(Color.web("#34D399"));
        lblActoresTitulo.setFont(Font.font("SansSerif", FontWeight.BOLD, 11.5));

        ListView<String> listaActores = new ListView<>(viewModel.getEstadoActoresVivo());
        listaActores.setPrefHeight(165);
        listaActores.setStyle("-fx-control-inner-background: #0F172A; -fx-background-color: #0F172A; "
                + "-fx-font-family: 'Monospaced'; -fx-font-size: 10.2px;");

        Label lblBitacoraTitulo = new Label("BITÁCORA DE SINCRONIZACIÓN");
        lblBitacoraTitulo.setTextFill(Color.web("#F59E0B"));
        lblBitacoraTitulo.setFont(Font.font("SansSerif", FontWeight.BOLD, 11.5));

        ListView<String> listaEventos = new ListView<>(viewModel.getBitacoraEventos());
        listaEventos.setStyle("-fx-control-inner-background: #0F172A; -fx-background-color: #0F172A; "
                + "-fx-font-family: 'Monospaced'; -fx-font-size: 10px;");
        VBox.setVgrow(listaEventos, Priority.ALWAYS);

        panel.getChildren().addAll(
                lblMetricasTitulo,
                lblMetricasCuerpo,
                cajaBarras,
                lblActoresTitulo,
                listaActores,
                lblBitacoraTitulo,
                listaEventos
        );
        return panel;
    }

    private HBox crearFilaOcupacion(
            String nombre,
            javafx.beans.property.ReadOnlyDoubleProperty propiedad,
            String colorHex
    ) {
        Label lblNom = new Label(nombre);
        lblNom.setTextFill(Color.web("#CBD5E1"));
        lblNom.setFont(Font.font("SansSerif", 10.5));
        lblNom.setPrefWidth(122);

        ProgressBar barra = new ProgressBar(0.0);
        barra.progressProperty().bind(propiedad);
        barra.setPrefWidth(126);
        barra.setPrefHeight(12);
        barra.setStyle("-fx-accent: " + colorHex + "; -fx-control-inner-background: #1E293B;");

        Label lblPct = new Label();
        lblPct.textProperty().bind(Bindings.format("%.0f%%", propiedad.multiply(100.0)));
        lblPct.setTextFill(Color.web("#F8FAFC"));
        lblPct.setFont(Font.font("Monospaced", FontWeight.BOLD, 10.5));
        lblPct.setPrefWidth(40);
        lblPct.setAlignment(Pos.CENTER_RIGHT);

        HBox fila = new HBox(6, lblNom, barra, lblPct);
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    private StackPane crearOverlayConfiguracion() {
        StackPane fondoModal = new StackPane();
        fondoModal.setLayoutX(0);
        fondoModal.setLayoutY(68);
        fondoModal.setPrefSize(1280, 692);
        fondoModal.setStyle("-fx-background-color: rgba(2, 6, 23, 0.78);");
        fondoModal.visibleProperty().bind(viewModel.mostrarPanelConfiguracionProperty());

        VBox tarjeta = new VBox(12);
        tarjeta.setMaxSize(610, 520);
        tarjeta.setPadding(new Insets(20, 24, 20, 24));
        tarjeta.setStyle("-fx-background-color: #1E293B; -fx-background-radius: 12; "
                + "-fx-border-color: #38BDF8; -fx-border-width: 1.8; -fx-border-radius: 12;");

        Label titulo = new Label("Configuración de Parámetros del Simulador");
        titulo.setTextFill(Color.WHITE);
        titulo.setFont(Font.font("SansSerif", FontWeight.BOLD, 17));

        Label subtitulo = new Label("Define el número de actores concurrentes, capacidades de recursos y tiempos base antes de iniciar.");
        subtitulo.setTextFill(Color.web("#94A3B8"));
        subtitulo.setFont(Font.font("SansSerif", 12));
        subtitulo.setWrapText(true);

        HBox barraPresets = new HBox(8);
        barraPresets.setAlignment(Pos.CENTER_LEFT);
        Label lblPresets = new Label("Perfiles rápidos:");
        lblPresets.setTextFill(Color.web("#CBD5E1"));
        Button btnPreset1 = estilizarBoton("Balanceado", "#0284C7");
        btnPreset1.setOnAction(e -> viewModel.cargarPresetBalanceado());
        Button btnPreset2 = estilizarBoton("Cuello en Bahías", "#D97706");
        btnPreset2.setOnAction(e -> viewModel.cargarPresetCuelloBahias());
        Button btnPreset3 = estilizarBoton("Cuello en Mostrador", "#9333EA");
        btnPreset3.setOnAction(e -> viewModel.cargarPresetCuelloMostrador());
        barraPresets.getChildren().addAll(lblPresets, btnPreset1, btnPreset2, btnPreset3);

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(10);

        agregarCampoFormulario(grid, 0, "Total de vehículos (1 - 100):", viewModel.entradaVehiculosProperty());
        agregarCampoFormulario(grid, 1, "Mecánicos concurrentes (1 - 12):", viewModel.entradaMecanicosProperty());
        agregarCampoFormulario(grid, 2, "Almacenistas concurrentes (1 - 10):", viewModel.entradaAlmacenistasProperty());
        agregarCampoFormulario(grid, 3, "Bahías de servicio — Semaphore (1 - 8):", viewModel.entradaBahiasProperty());
        agregarCampoFormulario(grid, 4, "Capacidad mostrador — Monitor (1 - 10):", viewModel.entradaMostradorProperty());
        agregarCampoFormulario(grid, 5, "Intervalo medio de llegada (ms):", viewModel.entradaTiempoLlegadaProperty());
        agregarCampoFormulario(grid, 6, "Tiempo base mecánico (ms):", viewModel.entradaTiempoMecanicoProperty());
        agregarCampoFormulario(grid, 7, "Tiempo base almacén (ms):", viewModel.entradaTiempoAlmacenProperty());

        Label lblError = new Label();
        lblError.textProperty().bind(viewModel.mensajeErrorConfigProperty());
        lblError.setTextFill(Color.web("#F87171"));
        lblError.setFont(Font.font("SansSerif", FontWeight.BOLD, 12));
        lblError.setWrapText(true);

        HBox acciones = new HBox(12);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        Button btnGuardarVerEscena = estilizarBoton("Aplicar y ver taller", "#475569");
        btnGuardarVerEscena.setOnAction(e -> viewModel.cerrarPanelConfiguracion());

        Button btnArrancar = estilizarBoton("▶ Validar e Iniciar Simulación", "#16A34A");
        btnArrancar.setOnAction(e -> viewModel.iniciarSimulacion());
        acciones.getChildren().addAll(btnGuardarVerEscena, btnArrancar);

        tarjeta.getChildren().addAll(titulo, subtitulo, barraPresets, grid, lblError, acciones);
        fondoModal.getChildren().add(tarjeta);
        return fondoModal;
    }

    private StackPane crearModalResumenFinal() {
        StackPane fondoModal = new StackPane();
        fondoModal.setLayoutX(0);
        fondoModal.setLayoutY(68);
        fondoModal.setPrefSize(1280, 692);
        fondoModal.setStyle("-fx-background-color: rgba(2, 6, 23, 0.76);");
        fondoModal.visibleProperty().bind(viewModel.mostrarResumenFinalProperty());

        VBox tarjeta = new VBox(14);
        tarjeta.setMaxSize(560, 420);
        tarjeta.setPadding(new Insets(22));
        tarjeta.setStyle("-fx-background-color: #1E293B; -fx-background-radius: 12; "
                + "-fx-border-color: #10B981; -fx-border-width: 2; -fx-border-radius: 12;");

        Label titulo = new Label("Resumen Estadístico de la Simulación");
        titulo.setTextFill(Color.web("#34D399"));
        titulo.setFont(Font.font("SansSerif", FontWeight.BOLD, 17));

        Label cuerpo = new Label();
        cuerpo.textProperty().bind(viewModel.resumenFinalTextoProperty());
        cuerpo.setTextFill(Color.web("#F1F5F9"));
        cuerpo.setFont(Font.font("Monospaced", 12.2));
        cuerpo.setWrapText(true);
        cuerpo.setPadding(new Insets(12));
        cuerpo.setMaxWidth(Double.MAX_VALUE);
        cuerpo.setStyle("-fx-background-color: #0F172A; -fx-background-radius: 8;");

        HBox botones = new HBox(10);
        botones.setAlignment(Pos.CENTER_RIGHT);
        Button btnNuevaConfig = estilizarBoton("Configurar nueva corrida", "#0284C7");
        btnNuevaConfig.setOnAction(e -> viewModel.abrirPanelConfiguracion());

        Button btnCerrar = estilizarBoton("Cerrar resumen", "#475569");
        btnCerrar.setOnAction(e -> viewModel.cerrarResumenFinal());
        botones.getChildren().addAll(btnNuevaConfig, btnCerrar);

        tarjeta.getChildren().addAll(titulo, cuerpo, botones);
        fondoModal.getChildren().add(tarjeta);
        return fondoModal;
    }

    private void agregarCampoFormulario(
            GridPane grid,
            int fila,
            String etiqueta,
            javafx.beans.property.StringProperty propiedad
    ) {
        Label lbl = new Label(etiqueta);
        lbl.setTextFill(Color.web("#E2E8F0"));
        lbl.setFont(Font.font("SansSerif", 12.5));

        TextField campo = new TextField();
        campo.textProperty().bindBidirectional(propiedad);
        campo.setPrefWidth(150);
        campo.setStyle("-fx-background-color: #0F172A; -fx-text-fill: white; "
                + "-fx-border-color: #475569; -fx-border-radius: 6; -fx-background-radius: 6;");

        grid.add(lbl, 0, fila);
        grid.add(campo, 1, fila);
    }

    private Button estilizarBoton(String texto, String colorHex) {
        Button btn = new Button(texto);
        btn.setFont(Font.font("SansSerif", FontWeight.BOLD, 11.2));
        btn.setStyle("-fx-background-color: " + colorHex + "; -fx-text-fill: white; "
                + "-fx-background-radius: 7; -fx-padding: 6 11 6 11; -fx-cursor: hand;");
        return btn;
    }
}
