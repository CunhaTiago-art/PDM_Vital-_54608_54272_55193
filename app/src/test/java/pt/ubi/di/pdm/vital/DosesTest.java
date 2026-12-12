package pt.ubi.di.pdm.vital;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import pt.ubi.di.pdm.vital.util.Doses;

/** Formatação legível das quantidades inteiras e fracionadas de comprimidos. */
public class DosesTest {

    @Test
    public void formataFracoesAbaixoDeUmComprimido() {
        assertEquals("Um quarto de comprimido", Doses.formatarQuantidade(0.25));
        assertEquals("Meio comprimido", Doses.formatarQuantidade(0.5));
        assertEquals("Três quartos de comprimido", Doses.formatarQuantidade(0.75));
    }

    @Test
    public void formataQuantidadesInteirasNoSingularENoPlural() {
        assertEquals("1 comprimido", Doses.formatarQuantidade(1.0));
        assertEquals("2 comprimidos", Doses.formatarQuantidade(2.0));
    }

    @Test
    public void formataQuantidadesMistasComFracoes() {
        assertEquals("1 comprimido e ¼", Doses.formatarQuantidade(1.25));
        assertEquals("1 comprimido e meio", Doses.formatarQuantidade(1.5));
        assertEquals("2 comprimidos e ¾", Doses.formatarQuantidade(2.75));
    }
}
