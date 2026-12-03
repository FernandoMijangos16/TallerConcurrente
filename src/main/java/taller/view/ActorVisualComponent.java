package taller.view;

import com.almasb.fxgl.entity.component.Component;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/**
 * Componente FXGL responsable únicamente de interpolar con suavidad la posición
 * de cada entidad de actor y mostrar con alto contraste su tarea actual.
 */
public class ActorVisualComponent extends Component {

    public enum FormaActor {
        VEHICULO,
        MECANICO,
        ALMACENISTA
    }

    private final FormaActor forma;
    private final Rectangle chasisVehiculo;
    private final Circle avatarPersona;
    private final Text etiquetaId;
    private final Label etiquetaEstado;

    private double destinoX;
    private double destinoY;
    private double factorVelocidadAnimacion = 1.0;
    private boolean enPausa = false;

    public ActorVisualComponent(FormaActor forma, String codigoCorto, double xInicial, double yInicial) {
        this.forma = forma;
        this.destinoX = xInicial;
        this.destinoY = yInicial;

        etiquetaId = new Text(codigoCorto);
        etiquetaId.setFill(Color.WHITE);
        etiquetaId.setFont(Font.font("SansSerif", FontWeight.BOLD, 10.5));

        etiquetaEstado = new Label("");
        etiquetaEstado.setTextFill(Color.web("#F8FAFC"));
        etiquetaEstado.setFont(Font.font("SansSerif", FontWeight.BOLD, 9.0));
        etiquetaEstado.setPadding(new Insets(1, 5, 1, 5));
        etiquetaEstado.setStyle("-fx-background-color: rgba(15, 23, 42, 0.90); "
                + "-fx-background-radius: 6; -fx-border-color: #334155; -fx-border-width: 0.8; -fx-border-radius: 6;");

        if (forma == FormaActor.VEHICULO) {
            chasisVehiculo = new Rectangle(60, 26);
            chasisVehiculo.setArcWidth(10);
            chasisVehiculo.setArcHeight(10);
            chasisVehiculo.setStroke(Color.web("#F8FAFC"));
            chasisVehiculo.setStrokeWidth(1.5);
            chasisVehiculo.setFill(Color.web("#38BDF8"));
            avatarPersona = null;
        } else {
            chasisVehiculo = null;
            avatarPersona = new Circle(15.5);
            avatarPersona.setStroke(Color.web("#F8FAFC"));
            avatarPersona.setStrokeWidth(1.8);
            avatarPersona.setFill(forma == FormaActor.MECANICO ? Color.web("#64748B") : Color.web("#6366F1"));
        }
    }

    public VBox crearNodoGrafico() {
        StackPane cuerpo = new StackPane();
        if (forma == FormaActor.VEHICULO) {
            Rectangle parabrisas = new Rectangle(11, 18, Color.web("#0F172A", 0.45));
            parabrisas.setArcWidth(4);
            parabrisas.setArcHeight(4);
            parabrisas.setTranslateX(13);
            cuerpo.getChildren().addAll(chasisVehiculo, parabrisas, etiquetaId);
        } else {
            cuerpo.getChildren().addAll(avatarPersona, etiquetaId);
        }

        VBox contenedor = new VBox(1.5, cuerpo, etiquetaEstado);
        contenedor.setAlignment(Pos.CENTER);
        return contenedor;
    }

    public void actualizarDestinoYEstilo(
            double nuevoX,
            double nuevoY,
            Color colorFondo,
            String textoSubtitulo,
            double factorVelocidadSimulacion,
            boolean pausada
    ) {
        this.destinoX = nuevoX;
        this.destinoY = nuevoY;
        this.factorVelocidadAnimacion = Math.max(0.5, factorVelocidadSimulacion);
        this.enPausa = pausada;
        this.etiquetaEstado.setText(textoSubtitulo);
        Color colorTrazo = pausada ? Color.web("#FBBF24") : Color.web("#F8FAFC");
        if (chasisVehiculo != null) {
            chasisVehiculo.setFill(colorFondo);
            chasisVehiculo.setStroke(colorTrazo);
        } else if (avatarPersona != null) {
            avatarPersona.setFill(colorFondo);
            avatarPersona.setStroke(colorTrazo);
        }
    }

    @Override
    public void onUpdate(double tpf) {
        if (enPausa) {
            return;
        }
        double actualX = entity.getX();
        double actualY = entity.getY();
        double dx = destinoX - actualX;
        double dy = destinoY - actualY;
        double distancia = Math.hypot(dx, dy);

        if (distancia < 1.2) {
            entity.setPosition(destinoX, destinoY);
            return;
        }
        double rapidez = Math.min(1.0, tpf * 7.0 * Math.sqrt(factorVelocidadAnimacion));
        entity.setPosition(actualX + dx * rapidez, actualY + dy * rapidez);
    }
}
