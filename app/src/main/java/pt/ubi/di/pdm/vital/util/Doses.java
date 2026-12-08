package pt.ubi.di.pdm.vital.util;

/**
 * Apresentação das doses de medicamento.
 *
 * A quantidade por toma é guardada como número decimal, para suportar meios e
 * quartos de comprimido. Este método transforma esse número em texto legível
 * para uma pessoa idosa: "Meio comprimido" em vez de "0,5".
 *
 * Vive no pacote util e não numa Activity porque é usado também pela camada de
 * dados e pelos adapters das listas. Um modelo de dados não deve depender de um
 * ecrã: se a Activity mudar de nome ou desaparecer, nada disto pode partir.
 */
public final class Doses {

    private Doses() {
        // classe utilitária, não se instancia
    }

    public static String formatarQuantidade(double valor) {
        int inteiros = (int) Math.floor(valor + 1e-6);
        int quartos = (int) Math.round((valor - inteiros) * 4);

        if (quartos == 4) {
            inteiros++;
            quartos = 0;
        }

        if (inteiros == 0) {
            switch (quartos) {
                case 1: return "Um quarto de comprimido";
                case 2: return "Meio comprimido";
                case 3: return "Três quartos de comprimido";
                default: return "Meio comprimido";
            }
        }

        String base = inteiros + (inteiros == 1 ? " comprimido" : " comprimidos");
        switch (quartos) {
            case 1: return base + " e ¼";
            case 2: return base + " e meio";
            case 3: return base + " e ¾";
            default: return base;
        }
    }
}
