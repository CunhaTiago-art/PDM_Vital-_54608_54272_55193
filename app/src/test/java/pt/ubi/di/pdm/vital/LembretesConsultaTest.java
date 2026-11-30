package pt.ubi.di.pdm.vital;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import pt.ubi.di.pdm.vital.alarmes.LembretesConsulta;
import pt.ubi.di.pdm.vital.data.model.Consulta;

/** Contas dos lembretes de consultas (1 hora / 1 dia / 1 semana antes). */
public class LembretesConsultaTest {

    private static final long MIN = 60_000L;
    private static final long HORA = 60 * MIN;
    private static final long DIA = 24 * HORA;
    private static final long AGORA = 1_000_000_000_000L;

    private static Consulta consulta(long id, long dataHora, int lembreteMinutos) {
        Consulta c = new Consulta();
        c.setId(id);
        c.setDataHora(dataHora);
        c.setLembreteMinutos(lembreteMinutos);
        return c;
    }

    @Test
    public void lembreteDeUmDiaTocaVinteEQuatroHorasAntes() {
        Consulta c = consulta(1, AGORA + 3 * DIA, 1440);
        assertEquals(AGORA + 2 * DIA, LembretesConsulta.momentoDoLembrete(c));
    }

    @Test
    public void escolheOLembreteMaisCedoEntreVariasConsultas() {
        List<Consulta> consultas = Arrays.asList(
                consulta(1, AGORA + 10 * DIA, 1440),   // lembrete daqui a 9 dias
                consulta(2, AGORA + 2 * DIA, 60),      // lembrete daqui a 2 dias - 1h
                consulta(3, AGORA + 8 * DIA, 10080));  // lembrete daqui a 1 dia
        assertEquals(AGORA + DIA, LembretesConsulta.proximoMomento(consultas, AGORA));
    }

    @Test
    public void lembreteJaPassadoNaoEAgendado() {
        // Marcada para daqui a 2 dias com lembrete de 1 semana: a hora do lembrete já passou.
        List<Consulta> consultas = Collections.singletonList(consulta(1, AGORA + 2 * DIA, 10080));
        assertEquals(0, LembretesConsulta.proximoMomento(consultas, AGORA));
    }

    @Test
    public void semConsultasNaoHaLembrete() {
        assertEquals(0, LembretesConsulta.proximoMomento(Collections.emptyList(), AGORA));
    }

    @Test
    public void avisaSoAsConsultasCujoLembreteCaiNoIntervalo() {
        List<Consulta> consultas = Arrays.asList(
                consulta(1, AGORA + HORA, 60),          // lembrete agora
                consulta(2, AGORA + DIA + HORA, 1440),  // lembrete daqui a 1 hora
                consulta(3, AGORA + HORA, 60));         // outra à mesma hora
        List<Consulta> aAvisar = LembretesConsulta.porAvisar(consultas, AGORA - MIN, AGORA);
        assertEquals(2, aAvisar.size());
        assertEquals(1, aAvisar.get(0).getId());
        assertEquals(3, aAvisar.get(1).getId());
    }
}
