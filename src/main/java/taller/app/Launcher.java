package taller.app;

/**
 * Clase de arranque principal para ejecutar la aplicación FXGL desde Gradle con ./gradlew run.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        TallerApp.lanzar(args);
    }
}
