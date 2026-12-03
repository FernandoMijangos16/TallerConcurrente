package taller.view;

import com.almasb.fxgl.entity.component.Component;
import javafx.geometry.Pos;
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
 * de cada entidad de actor y actualizar su aspecto visual según su estado actual.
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
    private final Text etiquetaEstado;

    private double destinoX;
    private double destinoY;
    private double factorVelocidadAnimacion = 1.0;

    public ActorVisualComponent(FormaActor forma, String codigoCorto, double xInicial, double yInicial) {
        this.forma = forma;
        this.destinoX = xInicial;
        this.destinoY = yInicial;

        etiquetaId = new Text(codigoCorto);
        etiquetaId.setFill(Color.WHITE);
        etiquetaId.setFont(Font.font("SansSerif", FontWeight.BOLD, 11));

        etiquetaEstado = new Text("");
        etiquetaEstado.setFill(Color.web("#E2E8F0"));
        etiquetaEstado.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 9.5));

        if (forma == FormaActor.VEHICULO) {
            chasisVehiculo = new Rectangle(64, 30);
            chasisVehiculo.setArcWidth(12);
            chasisVehiculo.setArcHeight(12);
            chasisVehiculo.setStroke(Color.web("#F8FAFC"));
            chasisVehiculo.setStrokeWidth(1.5);
            chasisVehiculo.setFill(Color.web("#38BDF8"));
            avatarPersona = null;
        } else {
            chasisVehiculo = null;
            avatarPersona = new Circle(17);
            avatarPersona.setStroke(Color.web("#F8FAFC"));
            avatarPersona.setStrokeWidth(1.8);
            avatarPersona.setFill(forma == FormaActor.MECANICO ? Color.web("#64748B") : Color.web("#6366F1"));
        }
    }

    public VBox crearNodoGrafico() {
        StackPane cuerpo = new StackPane();
        if (forma == FormaActor.VEHICULO) {
            Rectangle parabrisas = new Rectangle(12, 22, Color.web("#0F172A", 0.45));
            parabrisas.setArcWidth(5);
            parabrisas.setArcHeight(5);
            parabrisas.setTranslateX(14);
            cuerpo.getChildren().addAll(chasisVehiculo, parabrisas, etiquetaId);
        } else {
            cuerpo.getChildren().addAll(avatarPersona, etiquetaId);
        }

        VBox contenedor = new VBox(2, cuerpo, etiquetaEstado);
        contenedor.setAlignment(Pos.CENTER);
        return contenedor;
    }

    public void actualizarDestinoYEstilo(
            double nuevoX,
            double nuevoY,
            Color colorFondo,
            String textoSubtitulo,
            double factorVelocidadSimulacion
    ) {
        this.destinoX = nuevoX;
        this.destinoY = nuevoY;
        this.factorVelocidadAnimacion = Math.max(0.5, factorVelocidadSimulacion);
        this.etiquetaEstado.setText(textoSubtitulo);
        if (chasisVehiculo != null) {
            chasisVehiculo.setFill(colorFondo);
        } else if (avatarPersona != null) {
            avatarPersona.setFill(colorFondo);
        }
    }

    @Override
    public void onUpdate(double tpf) {
        double actualX = entity.getX();
        double actualY = entity.getY();
        double dx = destinoX - actualX;
        double dy = destinoY - actualY;
        double distancia = Math.hypot(dx, dy);

        if (distancia < 1.2) {
            entity.setPosition(destinoX, destinoY);
            return;
        }
        double rapidez = Math.min(1.0, tpf * 6.5 * Math.sqrt(factorVelocidadAnimacion));
        entity.setPosition(actualX + dx * rapidez, actualY + dy * rapidez);
    }
}
