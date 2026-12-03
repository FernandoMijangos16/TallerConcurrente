package taller.app;

import com.almasb.fxgl.app.GameApplication;
import com.almasb.fxgl.app.GameSettings;
import com.almasb.fxgl.dsl.FXGL;
import javafx.scene.paint.Color;
import taller.model.TallerSimulador;
import taller.view.EscenaTallerFXGL;
import taller.view.PanelControlesFXGL;
import taller.viewmodel.SimuladorViewModel;

/**
 * Punto de ensamblaje MVVM sobre FXGL.
 * Conecta TallerSimulador (Model) -> SimuladorViewModel (ViewModel) -> Escena/Controles (View)
 * y garantiza la terminación ordenada de todos los hilos al cerrar la ventana.
 */
public class TallerApp extends GameApplication {

    private TallerSimulador modelo;
    private SimuladorViewModel viewModel;

    @Override
    protected void initSettings(GameSettings settings) {
        settings.setWidth(1280);
        settings.setHeight(760);
        settings.setTitle("Simulador Concurrente · Taller Mecánico Automotriz (FXGL + MVVM)");
        settings.setVersion("1.0");
        settings.setMainMenuEnabled(false);
        settings.setGameMenuEnabled(false);
    }

    @Override
    protected void initGame() {
        FXGL.getGameScene().setBackgroundColor(Color.web("#0F172A"));
        this.modelo = new TallerSimulador();
        this.viewModel = new SimuladorViewModel(modelo);
    }

    @Override
    protected void initUI() {
        EscenaTallerFXGL escenaTaller = new EscenaTallerFXGL(viewModel);
        PanelControlesFXGL panelControles = new PanelControlesFXGL(viewModel);

        // Anclar el plano del taller en el mundo FXGL con zIndex negativo para que las entidades
        // de los actores (zIndex = 50) siempre se dibujen por encima de las bahías y mostradores.
        FXGL.entityBuilder()
                .at(0, 0)
                .view(escenaTaller.getCapaEscenario())
                .zIndex(-100)
                .buildAndAttach();

        FXGL.getGameScene().addUINode(panelControles.getCapaControles());

        // Garantizar apagado ordenado al cerrar la ventana del sistema operativo
        if (FXGL.getPrimaryStage() != null) {
            FXGL.getPrimaryStage().setOnCloseRequest(evento -> {
                if (viewModel != null) {
                    viewModel.detenerSimulacion();
                }
            });
        }
    }

    public static void lanzar(String[] args) {
        launch(args);
    }
}
