package pt.ubi.di.pdm.vital;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import pt.ubi.di.pdm.vital.data.Converters;
import pt.ubi.di.pdm.vital.data.model.PapelMembro;

/** Verifica o mapeamento dos papéis de contactos e a tolerância do conversor Room. */
public class PapelContactoTest {

    @Test
    public void mapeiaPapelParaAsQuatroOpcoesDeContacto() {
        assertEquals(0, EmergenciaActivity.indicePapelContacto(PapelMembro.FILHA));
        assertEquals(0, EmergenciaActivity.indicePapelContacto(PapelMembro.FILHO));
        assertEquals(1, EmergenciaActivity.indicePapelContacto(PapelMembro.NETA));
        assertEquals(1, EmergenciaActivity.indicePapelContacto(PapelMembro.NETO));
        assertEquals(2, EmergenciaActivity.indicePapelContacto(PapelMembro.TERAPEUTA));
        assertEquals(3, EmergenciaActivity.indicePapelContacto(PapelMembro.OUTRO));
        assertEquals(3, EmergenciaActivity.indicePapelContacto(PapelMembro.CUIDADOR));
    }

    @Test
    public void preservaGeneroAoEditarSemMudarGrupo() {
        assertEquals(PapelMembro.FILHO, EmergenciaActivity.papelParaIndiceContacto(0, PapelMembro.FILHO));
        assertEquals(PapelMembro.FILHA, EmergenciaActivity.papelParaIndiceContacto(0, null));
        assertEquals(PapelMembro.NETO, EmergenciaActivity.papelParaIndiceContacto(1, PapelMembro.NETO));
        assertEquals(PapelMembro.NETA, EmergenciaActivity.papelParaIndiceContacto(1, null));
        assertEquals(PapelMembro.TERAPEUTA, EmergenciaActivity.papelParaIndiceContacto(2, PapelMembro.FILHA));
        assertEquals(PapelMembro.OUTRO, EmergenciaActivity.papelParaIndiceContacto(3, PapelMembro.FILHA));
    }

    @Test
    public void conversorAceitaOutroEMedicoLegado() {
        assertEquals(PapelMembro.OUTRO, Converters.paraPapel("OUTRO"));
        assertEquals(PapelMembro.TERAPEUTA, Converters.paraPapel("MEDICO"));
        assertEquals(PapelMembro.OUTRO, Converters.paraPapel("DESCONHECIDO"));
    }
}
