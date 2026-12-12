package pt.ubi.di.pdm.vital.alarmes;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import pt.ubi.di.pdm.vital.data.AppDatabase;
import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.model.RegistoToma;

/**
 * Agenda no AlarmManager apenas a próxima toma pendente e o próximo lembrete de consulta.
 * Quando as notificações estão desativadas na app, cancela ambos os alarmes para evitar
 * despertares desnecessários da CPU em modo Doze.
 */
public final class AgendadorAlarmes {

    private static final String TAG = "AgendadorAlarmes";

    static final String ACAO_ALARME = "pt.ubi.di.pdm.vital.action.ALARME_TOMA";
    static final String EXTRA_MOMENTO = "momento";
    static final String ACAO_LEMBRETE_CONSULTA = "pt.ubi.di.pdm.vital.action.LEMBRETE_CONSULTA";

    private static final int PEDIDO_ALARME = 1000;
    private static final int PEDIDO_CONSULTA = 1001;
    private static final long JANELA_INEXATA_MS = 5 * 60 * 1000L;

    /** Evita chamadas repetidas ao AlarmManager quando a hora agendada não mudou. */
    private static long ultimoAlarmeToma = -1L;
    private static long ultimoAlarmeConsulta = -1L;

    private AgendadorAlarmes() {
    }

    /** Versão assíncrona, segura para chamar a partir da thread principal. */
    public static void reagendar(Context contexto) {
        Context app = contexto.getApplicationContext();
        AppDatabase.EXECUTOR.execute(() -> {
            try {
                reagendarAgora(app);
            } catch (Exception e) {
                Log.e(TAG, "Falha ao reagendar o alarme", e);
            }
        });
    }

    /** Agenda ou cancela ambos os alarmes. Chamar fora da thread principal. */
    public static void reagendarAgora(Context contexto) {
        reagendarAgora(contexto, System.currentTimeMillis(), false);
    }

    /** Agenda ambos os alarmes para depois de {@code depoisDe}. */
    public static void reagendarAgora(Context contexto, long depoisDe) {
        reagendarAgora(contexto, depoisDe, false);
    }

    /** Força o reagendamento (usado após reinício, atualização da app ou mudança de hora). */
    public static void forcarReagendamentoAgora(Context contexto) {
        reagendarAgora(contexto, System.currentTimeMillis(), true);
    }

    private static void reagendarAgora(Context contexto, long depoisDe, boolean forcar) {
        Context app = contexto.getApplicationContext();
        AlarmManager alarmes = app.getSystemService(AlarmManager.class);
        if (alarmes == null) {
            return;
        }

        // Com notificações desligadas na app, cancela os alarmes para não acordar o telemóvel em Doze.
        if (!new SessionManager(app).isNotificacoesAtivas()) {
            cancelarSeNecessario(alarmes,
                    intencao(app, AlarmeReceiver.class, ACAO_ALARME, PEDIDO_ALARME, 0),
                    true, forcar);
            cancelarSeNecessario(alarmes,
                    intencao(app, LembreteConsultaReceiver.class, ACAO_LEMBRETE_CONSULTA, PEDIDO_CONSULTA, 0),
                    false, forcar);
            return;
        }

        AppDatabase bd = AppDatabase.getInstance(app);

        RegistoToma proxima = bd.registoTomaDao().obterProximaParaAlarme(depoisDe);
        long quandoToma = proxima == null ? 0 : proxima.getDataPrevista();
        if (forcar || quandoToma != ultimoAlarmeToma) {
            agendar(alarmes, intencao(app, AlarmeReceiver.class, ACAO_ALARME, PEDIDO_ALARME, quandoToma),
                    quandoToma);
            ultimoAlarmeToma = quandoToma;
        }

        long quandoConsulta = LembretesConsulta.proximoMomento(
                bd.consultaDao().listarFuturas(depoisDe), depoisDe);
        if (forcar || quandoConsulta != ultimoAlarmeConsulta) {
            agendar(alarmes, intencao(app, LembreteConsultaReceiver.class, ACAO_LEMBRETE_CONSULTA,
                    PEDIDO_CONSULTA, quandoConsulta), quandoConsulta);
            ultimoAlarmeConsulta = quandoConsulta;
        }

        Log.d(TAG, "Próxima toma: " + quandoToma + " · próximo lembrete de consulta: "
                + quandoConsulta);
    }

    private static void cancelarSeNecessario(AlarmManager alarmes, PendingIntent intencao,
                                             boolean ehToma, boolean forcar) {
        long ultimo = ehToma ? ultimoAlarmeToma : ultimoAlarmeConsulta;
        if (forcar || ultimo != 0L) {
            alarmes.cancel(intencao);
            if (ehToma) {
                ultimoAlarmeToma = 0L;
            } else {
                ultimoAlarmeConsulta = 0L;
            }
        }
    }

    private static void agendar(AlarmManager alarmes, PendingIntent intencao, long quando) {
        if (quando == 0) {
            alarmes.cancel(intencao);
        } else if (podeAgendarExato(alarmes)) {
            try {
                alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, intencao);
            } catch (SecurityException e) {
                alarmes.setWindow(AlarmManager.RTC_WAKEUP, quando, JANELA_INEXATA_MS, intencao);
                Log.w(TAG, "Sem permissão de alarme exato; a usar janela inexata");
            }
        } else {
            alarmes.setWindow(AlarmManager.RTC_WAKEUP, quando, JANELA_INEXATA_MS, intencao);
        }
    }

    private static boolean podeAgendarExato(AlarmManager alarmes) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms();
    }

    private static PendingIntent intencao(Context contexto, Class<?> receiver, String acao,
                                          int pedido, long momento) {
        Intent intent = new Intent(contexto, receiver)
                .setAction(acao)
                .putExtra(EXTRA_MOMENTO, momento);
        return PendingIntent.getBroadcast(contexto, pedido, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
