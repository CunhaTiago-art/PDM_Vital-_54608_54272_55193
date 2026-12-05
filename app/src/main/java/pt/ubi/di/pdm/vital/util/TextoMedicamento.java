package pt.ubi.di.pdm.vital.util;

/**
 * Texto dos medicamentos: separar o nome da dosagem e descrever a quantidade.
 *
 * Fica em util, sem nada de Android, para que o modelo de dados e os adapters
 * não dependam de uma Activity e para poder ser testado sem emulador.
 */
public final class TextoMedicamento {

    private TextoMedicamento() {
    }

    /**
     * Separa "Metformina 500 mg" em {"Metformina", "500 mg"}.
     *
     * A dosagem começa na primeira PALAVRA que começa por um algarismo. Um
     * algarismo a meio de uma palavra faz parte do nome: "Vitamina B12" e
     * "Vitamina D3 1000 UI" ficam com o nome inteiro ("Vitamina B12",
     * "Vitamina D3") — antes eram cortados em "Vitamina B" + "12".
     *
     * @return {nome, dosagem}; a dosagem é null quando não há nenhuma
     */
    public static String[] separarNomeEDosagem(String texto) {
        String limpo = texto == null ? "" : texto.trim().replaceAll("\\s+", " ");
        String[] palavras = limpo.split(" ");
        for (int i = 1; i < palavras.length; i++) {
            if (!palavras[i].isEmpty() && Character.isDigit(palavras[i].charAt(0))) {
                StringBuilder nome = new StringBuilder();
                for (int j = 0; j < i; j++) {
                    if (j > 0) {
                        nome.append(' ');
                    }
                    nome.append(palavras[j]);
                }
                StringBuilder dosagem = new StringBuilder();
                for (int j = i; j < palavras.length; j++) {
                    if (j > i) {
                        dosagem.append(' ');
                    }
                    dosagem.append(palavras[j]);
                }
                return new String[]{nome.toString(), dosagem.toString()};
            }
        }
        return new String[]{limpo, null};
    }

    /** "1 comprimido", "Meio comprimido", "2 comprimidos e ¼"... (passos de 0,25). */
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
                default: return "0 comprimidos";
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
