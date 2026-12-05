package pt.ubi.di.pdm.vital.data.model;

/** Papel de cada pessoa dentro da rede de apoio do idoso. */
public enum PapelMembro {
    IDOSO("Idoso"),
    FILHA("Filha"),
    FILHO("Filho"),
    NETO("Neto"),
    NETA("Neta"),
    ENFERMEIRO("Enfermeiro"),
    TERAPEUTA_OCUPACIONAL("Terapeuta ocupacional"),
    CUIDADOR("Cuidador");

    /**
     * Nome antigo de TERAPEUTA_OCUPACIONAL. Membros gravados (no telemóvel ou no
     * Firestore) antes da troca de "Médico" por "Terapeuta ocupacional" ainda
     * trazem este valor e são lidos como terapeuta ocupacional.
     */
    private static final String NOME_ANTIGO_MEDICO = "MEDICO";

    private final String etiqueta;

    PapelMembro(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto a mostrar na interface (ex.: chips da Comunidade). */
    public String getEtiqueta() {
        return etiqueta;
    }

    /**
     * Converte o nome guardado no papel, aceitando o nome antigo "MEDICO".
     * Lança IllegalArgumentException para um nome desconhecido, como valueOf.
     */
    public static PapelMembro deNome(String nome) {
        if (NOME_ANTIGO_MEDICO.equals(nome)) {
            return TERAPEUTA_OCUPACIONAL;
        }
        return valueOf(nome);
    }
}
