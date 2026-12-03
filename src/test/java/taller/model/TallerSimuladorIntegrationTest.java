package taller.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class TallerSimuladorIntegrationTest {

    @Test
    void simulacionCompletaAtiendeTodosLosVehiculosYCierraSinHilosVivos() throws Exception {
        TallerSimulador simulador = new TallerSimulador();
        ParametrosSimulacion params = new ParametrosSimulacion(10, 3, 2, 2, 2, 25L, 60L, 45L);
        simulador.configurar(params);
        simulador.cambiarVelocidad(4.0);

        simulador.iniciar();
        boolean terminoATiempo = simulador.esperarTerminacion(10_000L);

        assertTrue(terminoATiempo, "La simulación debe concluir dentro del tiempo límite");
        assertEquals(EstadoSimulacion.FINALIZADA, simulador.getEstadoSimulacion());
        assertEquals(0, simulador.contarHilosActoresVivos(), "No deben quedar hilos vivos al finalizar");

        EstadisticasTaller stats = simulador.construirEstadisticas();
        assertEquals(10, stats.vehiculosAtendidos());
        assertEquals(10, stats.pedidosGenerados());
        assertEquals(10, stats.refaccionesEntregadas());
        assertTrue(stats.tiempoPromedioEstanciaMs() > 0.0);
        assertTrue(stats.porcentajeOcupacionBahias() > 0.0 && stats.porcentajeOcupacionBahias() <= 100.0);
    }

    @Test
    void pausaYReanudacionDetienenEnPuntoSeguroYContinuanSinPerderEstado() throws Exception {
        TallerSimulador simulador = new TallerSimulador();
        ParametrosSimulacion params = new ParametrosSimulacion(6, 2, 2, 2, 2, 40L, 120L, 90L);
        simulador.configurar(params);
        simulador.cambiarVelocidad(2.0);

        simulador.iniciar();
        Thread.sleep(70L);
        simulador.pausar();
        assertEquals(EstadoSimulacion.PAUSADA, simulador.getEstadoSimulacion());

        Thread.sleep(60L);
        int atendidosAlPausar = simulador.construirEstadisticas().vehiculosAtendidos();
        Thread.sleep(150L);
        int atendidosDurantePausa = simulador.construirEstadisticas().vehiculosAtendidos();
        assertEquals(atendidosAlPausar, atendidosDurantePausa,
                "Durante la pausa ningún vehículo adicional debe completarse");

        simulador.reanudar();
        assertEquals(EstadoSimulacion.EN_EJECUCION, simulador.getEstadoSimulacion());
        simulador.cambiarVelocidad(4.0);

        assertTrue(simulador.esperarTerminacion(10_000L));
        assertEquals(6, simulador.construirEstadisticas().vehiculosAtendidos());
        assertEquals(0, simulador.contarHilosActoresVivos());
    }

    @Test
    void detenerTerminaOrdenadamenteTodosLosHilosEnEjecucion() throws Exception {
        TallerSimulador simulador = new TallerSimulador();
        ParametrosSimulacion params = new ParametrosSimulacion(25, 4, 2, 3, 2, 80L, 400L, 300L);
        simulador.configurar(params);

        simulador.iniciar();
        Thread.sleep(140L);
        simulador.detener();

        assertEquals(EstadoSimulacion.DETENIDA, simulador.getEstadoSimulacion());
        assertEquals(0, simulador.contarHilosActoresVivos(),
                "Al detener la simulación, todos los hilos de actores deben terminar limpiamente");
    }

    @Test
    void verificacionEstrictaDeAislamientoArquitectonicoMVVM() throws IOException {
        Path raizCodigo = Path.of("src/main/java/taller");
        if (!Files.exists(raizCodigo)) {
            return;
        }
        try (Stream<Path> archivosModel = Files.walk(raizCodigo.resolve("model"))) {
            List<Path> fuentes = archivosModel.filter(p -> p.toString().endsWith(".java")).toList();
            for (Path archivo : fuentes) {
                String codigo = Files.readString(archivo);
                assertFalse(codigo.contains("import javafx."),
                        "Model no debe importar JavaFX: " + archivo.getFileName());
                assertFalse(codigo.contains("import com.almasb.fxgl"),
                        "Model no debe importar FXGL: " + archivo.getFileName());
            }
        }
        try (Stream<Path> archivosVm = Files.walk(raizCodigo.resolve("viewmodel"))) {
            List<Path> fuentes = archivosVm.filter(p -> p.toString().endsWith(".java")).toList();
            for (Path archivo : fuentes) {
                String codigo = Files.readString(archivo);
                assertFalse(codigo.contains("import com.almasb.fxgl"),
                        "ViewModel no debe importar FXGL: " + archivo.getFileName());
                assertFalse(codigo.contains("import javafx.scene."),
                        "ViewModel no debe importar javafx.scene: " + archivo.getFileName());
            }
        }
    }
}
