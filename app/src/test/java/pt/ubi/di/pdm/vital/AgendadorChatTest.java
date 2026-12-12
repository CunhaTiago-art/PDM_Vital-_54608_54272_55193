package pt.ubi.di.pdm.vital;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import pt.ubi.di.pdm.vital.alarmes.AgendadorChat;

/**
 * Regras puras do agendamento e do recuo progressivo do chat em segundo plano.
 */
public class AgendadorChatTest {

    @Test
    public void soAgendaQuandoHaFamiliaENotificacoesAtivasEAutorizadas() {
        assertTrue(AgendadorChat.deveAgendar(true, true, true));

        assertFalse(AgendadorChat.deveAgendar(false, true, true));
        assertFalse(AgendadorChat.deveAgendar(true, false, true));
        assertFalse(AgendadorChat.deveAgendar(true, true, false));
        assertFalse(AgendadorChat.deveAgendar(false, false, false));
    }

    @Test
    public void recuoProgressivoAumentaAteAoLimiteDeQuinzeMinutos() {
        assertEquals(30_000L, AgendadorChat.calcularProximoAtrasoMs(-1));
        assertEquals(30_000L, AgendadorChat.calcularProximoAtrasoMs(0));
        assertEquals(2 * 60_000L, AgendadorChat.calcularProximoAtrasoMs(1));
        assertEquals(5 * 60_000L, AgendadorChat.calcularProximoAtrasoMs(2));
        assertEquals(15 * 60_000L, AgendadorChat.calcularProximoAtrasoMs(3));
        assertEquals(15 * 60_000L, AgendadorChat.calcularProximoAtrasoMs(20));
    }

    @Test
    public void alarmeExatoUsadoApenasNaPrimeiraVerificacaoRapida() {
        assertTrue(AgendadorChat.usarAlarmeExato(0));
        assertFalse(AgendadorChat.usarAlarmeExato(1));
        assertFalse(AgendadorChat.usarAlarmeExato(2));
        assertFalse(AgendadorChat.usarAlarmeExato(3));
    }
}
