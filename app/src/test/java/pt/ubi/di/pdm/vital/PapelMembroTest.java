package pt.ubi.di.pdm.vital;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import pt.ubi.di.pdm.vital.data.model.PapelMembro;

/** "Médico" passou a "Terapeuta ocupacional" sem partir dados já gravados. */
public class PapelMembroTest {

    @Test
    public void nomeAntigoMedicoLeComoTerapeutaOcupacional() {
        assertEquals(PapelMembro.TERAPEUTA_OCUPACIONAL, PapelMembro.deNome("MEDICO"));
    }

    @Test
    public void nomesAtuaisContinuamIguais() {
        assertEquals(PapelMembro.TERAPEUTA_OCUPACIONAL, PapelMembro.deNome("TERAPEUTA_OCUPACIONAL"));
        assertEquals(PapelMembro.FILHA, PapelMembro.deNome("FILHA"));
    }

    @Test
    public void etiquetaMostradaNaInterface() {
        assertEquals("Terapeuta ocupacional", PapelMembro.TERAPEUTA_OCUPACIONAL.getEtiqueta());
    }

    @Test(expected = IllegalArgumentException.class)
    public void nomeDesconhecidoContinuaARecusar() {
        PapelMembro.deNome("PILOTO");
    }
}
