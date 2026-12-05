package pt.ubi.di.pdm.vital;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import pt.ubi.di.pdm.vital.util.TextoMedicamento;

/** Nome/dosagem e texto da quantidade, como aparecem na Caixa, no dashboard e no alarme. */
public class TextoMedicamentoTest {

    @Test
    public void separaNomeEDosagemNaPrimeiraPalavraNumerica() {
        assertArrayEquals(new String[]{"Metformina", "500 mg"},
                TextoMedicamento.separarNomeEDosagem("Metformina 500 mg"));
    }

    @Test
    public void algarismoNoMeioDaPalavraFazParteDoNome() {
        // Antes: "Vitamina B" + "12".
        assertArrayEquals(new String[]{"Vitamina B12", null},
                TextoMedicamento.separarNomeEDosagem("Vitamina B12"));
        assertArrayEquals(new String[]{"Vitamina D3", "1000 UI"},
                TextoMedicamento.separarNomeEDosagem("Vitamina D3 1000 UI"));
    }

    @Test
    public void semDosagemFicaSoONome() {
        assertArrayEquals(new String[]{"Ben-u-ron", null},
                TextoMedicamento.separarNomeEDosagem("  Ben-u-ron  "));
    }

    @Test
    public void nomeQueComecaPorNumeroNaoFicaVazio() {
        // A primeira palavra é sempre nome, mesmo que comece por um algarismo.
        assertArrayEquals(new String[]{"5-Fluorouracilo", null},
                TextoMedicamento.separarNomeEDosagem("5-Fluorouracilo"));
    }

    @Test
    public void quantidadesEmQuartos() {
        assertEquals("1 comprimido", TextoMedicamento.formatarQuantidade(1.0));
        assertEquals("2 comprimidos", TextoMedicamento.formatarQuantidade(2.0));
        assertEquals("Meio comprimido", TextoMedicamento.formatarQuantidade(0.5));
        assertEquals("Um quarto de comprimido", TextoMedicamento.formatarQuantidade(0.25));
        assertEquals("1 comprimido e meio", TextoMedicamento.formatarQuantidade(1.5));
        assertEquals("2 comprimidos e ¾", TextoMedicamento.formatarQuantidade(2.75));
    }
}
