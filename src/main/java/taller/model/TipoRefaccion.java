package taller.model;

public enum TipoRefaccion {
    BALATAS_FRENO("Balatas de freno", "Frenos"),
    FILTRO_ACEITE("Filtro y aceite", "Aceite"),
    KIT_BUJIAS("Kit de bujías", "Bujías"),
    BATERIA_12V("Batería 12V", "Batería"),
    AMORTIGUADOR("Amortiguador", "Amortig.");

    private final String nombre;
    private final String nombreCorto;

    TipoRefaccion(String nombre, String nombreCorto) {
        this.nombre = nombre;
        this.nombreCorto = nombreCorto;
    }

    public String getNombre() {
        return nombre;
    }

    public String getNombreCorto() {
        return nombreCorto;
    }

    public static TipoRefaccion porIndice(int indice) {
        TipoRefaccion[] valores = values();
        return valores[Math.floorMod(indice, valores.length)];
    }
}
