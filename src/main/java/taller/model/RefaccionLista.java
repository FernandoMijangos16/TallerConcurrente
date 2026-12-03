package taller.model;

public record RefaccionLista(
        int idPedido,
        int idVehiculo,
        int idMecanico,
        int idAlmacenista,
        TipoRefaccion tipo,
        long entregadaEnMs
) {
    public String etiquetaCorta() {
        return "R#" + idPedido + "->M" + idMecanico + "\n" + tipo.getNombreCorto();
    }
}
