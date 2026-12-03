package taller.model;

public enum TipoRefaccion {
    BALATAS_FRENO("Balatas de freno"),
    FILTRO_ACEITE("Filtro y aceite"),
    KIT_BUJIAS("Kit de bujías"),
    BATERIA_12V("Batería 12V"),
    AMORTIGUADOR("Amortiguador");

    private final String nombre;

    TipoRefaccion(String nombre) {
        this.nombre = nombre;
    }

    public String getNombre() {
        return nombre;
    }

    public static TipoRefaccion porIndice(int indice) {
        TipoRefaccion[] valores = values();
        return valores[Math.floorMod(indice, valores.length)];
    }
}
