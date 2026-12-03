package taller.model;

public record PedidoRefaccion(
        int idPedido,
        int idVehiculo,
        int idMecanico,
        TipoRefaccion tipo,
        long creadoEnMs
) {
    public String etiquetaCorta() {
        return "P#" + idPedido + " (V" + idVehiculo + ":" + tipo.name().substring(0, 3) + ")";
    }
}
