package pt.ubi.di.pdm.vital;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import pt.ubi.di.pdm.vital.alarmes.NotificacoesToma;

/**
 * Regras de combinação entre as preferências da app (Definições)
 * e as permissões do Android para notificações e alarme no ecrã bloqueado.
 */
public class NotificacoesPreferenciasTest {

    @Test
    public void notificacoesSoFicamAtivasQuandoAppESistemaPermitem() {
        assertTrue(NotificacoesToma.notificacoesEfetivamenteAtivas(true, true));
        assertFalse(NotificacoesToma.notificacoesEfetivamenteAtivas(false, true));
        assertFalse(NotificacoesToma.notificacoesEfetivamenteAtivas(true, false));
        assertFalse(NotificacoesToma.notificacoesEfetivamenteAtivas(false, false));
    }

    @Test
    public void ecraInteiroSoFicaAtivoQuandoAppESistemaPermitem() {
        assertTrue(NotificacoesToma.ecraInteiroEfetivamenteAtivo(true, true));
        assertFalse(NotificacoesToma.ecraInteiroEfetivamenteAtivo(false, true));
        assertFalse(NotificacoesToma.ecraInteiroEfetivamenteAtivo(true, false));
        assertFalse(NotificacoesToma.ecraInteiroEfetivamenteAtivo(false, false));
    }
}
