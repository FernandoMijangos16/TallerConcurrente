package taller.model;

/**
 * Monitor de control temporal de la simulación.
 * Gestiona pausa segura (sin Thread.suspend()), factor de velocidad en vivo y detención ordenada
 * mediante synchronized, wait() y notifyAll().
 */
public class RelojSimulacion {

    private boolean pausado = false;
    private volatile boolean activo = true;
    private volatile double factorVelocidad = 1.0;

    private final long inicioNano;
    private long acumuladoPausaNano = 0L;
    private long inicioPausaActualNano = 0L;

    public RelojSimulacion() {
        this.inicioNano = System.nanoTime();
    }

    public synchronized void pausar() {
        if (!pausado && activo) {
            pausado = true;
            inicioPausaActualNano = System.nanoTime();
        }
    }

    public synchronized void reanudar() {
        if (pausado) {
            acumuladoPausaNano += (System.nanoTime() - inicioPausaActualNano);
            pausado = false;
            notifyAll();
        }
    }

    public synchronized boolean isPausado() {
        return pausado;
    }

    public void setFactorVelocidad(double factor) {
        if (factor < 0.25 || factor > 10.0) {
            throw new IllegalArgumentException("El factor de velocidad debe estar entre 0.25x y 10x.");
        }
        this.factorVelocidad = factor;
        synchronized (this) {
            notifyAll();
        }
    }

    public double getFactorVelocidad() {
        return factorVelocidad;
    }

    public synchronized void detener() {
        if (pausado) {
            acumuladoPausaNano += (System.nanoTime() - inicioPausaActualNano);
            pausado = false;
        }
        activo = false;
        notifyAll();
    }

    public boolean isActivo() {
        return activo;
    }

    /**
     * Tiempo efectivo de simulación transcurrido (descontando pausas).
     */
    public synchronized long tiempoEfectivoMs() {
        long ahora = System.nanoTime();
        long pausaExtra = pausado ? (ahora - inicioPausaActualNano) : 0L;
        long netoNano = Math.max(0L, (ahora - inicioNano) - acumuladoPausaNano - pausaExtra);
        return netoNano / 1_000_000L;
    }

    /**
     * Punto seguro de sincronización: si la simulación está en pausa, el hilo espera
     * dentro de un ciclo while sin consumir CPU ni perder su estado.
     */
    public void esperarPuntoSeguro() throws InterruptedException {
        synchronized (this) {
            while (pausado && activo) {
                wait();
            }
            if (!activo || Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Simulación detenida");
            }
        }
    }

    /**
     * Ejecuta una espera escalada en vivo por el factorVelocidad actual,
     * reaccionando de inmediato ante pausa, cambio de velocidad o detención.
     */
    public void dormirEscalable(long duracionBaseMs) throws InterruptedException {
        double restanteVirtualMs = Math.max(0.0, duracionBaseMs);
        while (restanteVirtualMs > 0.5) {
            esperarPuntoSeguro();
            double velocidadActual = factorVelocidad;
            long pasoRealMs = Math.max(4L, Math.min(35L, Math.round(restanteVirtualMs / velocidadActual)));
            long antesNano = System.nanoTime();
            synchronized (this) {
                if (!activo) {
                    throw new InterruptedException("Simulación detenida");
                }
                if (!pausado) {
                    wait(pasoRealMs);
                }
            }
            if (!activo || Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Simulación detenida");
            }
            if (!isPausado()) {
                double realTranscurridoMs = (System.nanoTime() - antesNano) / 1_000_000.0;
                restanteVirtualMs -= realTranscurridoMs * factorVelocidad;
            }
        }
        esperarPuntoSeguro();
    }
}
