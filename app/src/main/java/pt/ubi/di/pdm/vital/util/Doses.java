package pt.ubi.di.pdm.vital.util;

/** Formata quantidades decimais (ex.: 0.5 → "Meio comprimido") de forma legível. */
public final class Doses {

    private Doses() {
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
