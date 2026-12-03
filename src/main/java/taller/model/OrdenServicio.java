package taller.model;

/**
 * Monitor intrínseco (synchronized + wait/notifyAll) que sincroniza a un Vehículo específico
 * estacionado en bahía con el Mecánico que ejecuta su reparación.
 */
public class OrdenServicio {

    private final int idVehiculo;
    private final int indiceBahia;
    private final TipoRefaccion fallaDetectada;

    private boolean completada = false;
    private boolean cancelada = false;
    private int idMecanicoAsignado = -1;

    public OrdenServicio(int idVehiculo, int indiceBahia, TipoRefaccion fallaDetectada) {
        this.idVehiculo = idVehiculo;
        this.indiceBahia = indiceBahia;
        this.fallaDetectada = fallaDetectada;
    }

    public int getIdVehiculo() {
        return idVehiculo;
    }

    public int getIndiceBahia() {
        return indiceBahia;
    }

    public TipoRefaccion getFallaDetectada() {
        return fallaDetectada;
    }

    public synchronized void asignarMecanico(int idMecanico) {
        this.idMecanicoAsignado = idMecanico;
        notifyAll();
    }

    public synchronized int getIdMecanicoAsignado() {
        return idMecanicoAsignado;
    }

    public synchronized void marcarCompletada() {
        this.completada = true;
        notifyAll();
    }

    public synchronized void cancelar() {
        this.cancelada = true;
        notifyAll();
    }

    public synchronized boolean isCompletada() {
        return completada;
    }

    /**
     * El hilo del vehículo espera pasivamente dentro de un ciclo while hasta que su servicio concluya
     * o la simulación se cancele.
     */
    public synchronized void esperarConclusion() throws InterruptedException {
        while (!completada && !cancelada) {
            wait();
        }
        if (cancelada && !completada) {
            throw new InterruptedException("Orden de servicio cancelada para vehículo #" + idVehiculo);
        }
    }
}
