package pt.ubi.di.pdm.vital.alarmes;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import pt.ubi.di.pdm.vital.VitalApp;
import pt.ubi.di.pdm.vital.data.SessionManager;

/**
 * Agenda verificações periódicas curtas ao chat da família em segundo plano,
 * permitindo entregar notificações mesmo com a app minimizada ou fechada.
 *
 * Para poupar bateria:
 * - enquanto a app está em primeiro plano, o alarme fica cancelado (as escutas
 *   em tempo real do Firestore já estão ativas);
 * - em segundo plano usa recuo progressivo (30 s → 2 min → 5 min → 15 min),
 *   usando alarme exato apenas na primeira verificação rápida e agendamento
 *   inexato agrupável pelo Android nas seguintes;
 * - quando as notificações estão desativadas ou não existe código de família,
 *   o alarme é cancelado por completo.
 */
public final class AgendadorChat {

    private static final String TAG = "AgendadorChat";

    static final String ACAO_VERIFICAR_CHAT = "pt.ubi.di.pdm.vital.action.VERIFICAR_CHAT";
    static final String EXTRA_TENTATIVAS = "tentativas_sem_novidades";
    private static final int PEDIDO_CHAT = 1002;

    /** Intervalos progressivos em segundo plano (reiniciados ao chegar mensagem nova). */
    public static final long[] INTERVALOS_BACKOFF_MS = {
            30_000L,          // 30 s logo após sair da app ou receber mensagem
            2 * 60_000L,      // 2 min
            5 * 60_000L,      // 5 min
            15 * 60_000L      // 15 min em repouso prolongado
    };

    private AgendadorChat() {
    }

    /** Verdadeiro só quando há família ligada e as notificações estão ativas e autorizadas. */
    public static boolean deveAgendar(boolean temFamilia,
                                      boolean notificacoesAtivas,
                                      boolean permissaoSistema) {
        return temFamilia
                && NotificacoesToma.notificacoesEfetivamenteAtivas(
                        notificacoesAtivas, permissaoSistema);
    }

    /** Calcula o atraso até à próxima verificação segundo o número de verificações vazias. */
    public static long calcularProximoAtrasoMs(int tentativasSemNovidades) {
        int indice = Math.max(0, Math.min(tentativasSemNovidades, INTERVALOS_BACKOFF_MS.length - 1));
        return INTERVALOS_BACKOFF_MS[indice];
    }

    /** Só a primeira verificação rápida (índice 0) pede alarme exato; as restantes agrupam-se. */
    public static boolean usarAlarmeExato(int tentativasSemNovidades) {
        return tentativasSemNovidades <= 0;
    }

    /** Agenda a primeira verificação rápida assim que a app passa a segundo plano. */
    public static void agendarAposSegundoPlano(Context contexto) {
        agendarComTentativas(contexto, 0);
    }

    /** Agenda a próxima verificação periódica com o nível de recuo indicado. */
    public static void agendarProxima(Context contexto, int tentativasSemNovidades) {
        agendarComTentativas(contexto, Math.max(0, tentativasSemNovidades));
    }

    /**
     * Reavalia o agendamento após mudar família, definições ou reiniciar o telemóvel.
     * Em primeiro plano cancela o alarme (o listener em tempo real trata do chat).
     */
    public static void atualizarAgendamento(Context contexto) {
        if (VitalApp.estaEmPrimeiroPlano()) {
            cancelar(contexto);
            return;
        }
        agendarComTentativas(contexto, 1);
    }

    public static void cancelar(Context contexto) {
        Context app = contexto.getApplicationContext();
        AlarmManager alarmes = app.getSystemService(AlarmManager.class);
        if (alarmes == null) {
            return;
        }
        alarmes.cancel(intencao(app, 0));
    }

    private static void agendarComTentativas(Context contexto, int tentativas) {
        Context app = contexto.getApplicationContext();
        AlarmManager alarmes = app.getSystemService(AlarmManager.class);
        if (alarmes == null) {
            return;
        }

        SessionManager sessao = new SessionManager(app);
        if (!deveAgendar(sessao.temFamilia(),
                sessao.isNotificacoesAtivas(),
                NotificacoesToma.temPermissaoNotificacoes(app))) {
            alarmes.cancel(intencao(app, 0));
            return;
        }

        long atrasoMs = calcularProximoAtrasoMs(tentativas);
        long quando = System.currentTimeMillis() + atrasoMs;
        PendingIntent pi = intencao(app, tentativas);
        try {
            if (usarAlarmeExato(tentativas) && podeAgendarExato(alarmes)) {
                alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
            } else {
                alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
            }
        } catch (SecurityException e) {
            alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
            Log.w(TAG, "Sem permissão de alarme exato; a usar agendamento inexato para o chat");
        }
    }

    private static boolean podeAgendarExato(AlarmManager alarmes) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms();
    }

    private static PendingIntent intencao(Context contexto, int tentativas) {
        Intent intent = new Intent(contexto, VerificadorChatReceiver.class)
                .setAction(ACAO_VERIFICAR_CHAT)
                .putExtra(EXTRA_TENTATIVAS, tentativas);
        return PendingIntent.getBroadcast(contexto, PEDIDO_CHAT, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
