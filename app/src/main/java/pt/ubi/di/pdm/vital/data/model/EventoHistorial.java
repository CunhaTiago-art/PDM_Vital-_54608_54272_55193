package pt.ubi.di.pdm.vital.data.model;

/**
 * Linha da lista do Historial. Junta numa só lista ordenada no tempo as tomas,
 * as consultas e as notas da rede de apoio (separadores Tudo / Tomas / Consultas / Notas).
 */
public class EventoHistorial {

    /** "TOMA", "CONSULTA" ou "NOTA" — define o prefixo e a cor apresentados na linha. */
    public String tipo;

    public String titulo;
    public String subtitulo;
    public long dataHora;
}
