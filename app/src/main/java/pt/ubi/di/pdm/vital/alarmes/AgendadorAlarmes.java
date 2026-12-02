package pt.ubi.di.pdm.vital.alarmes;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import pt.ubi.di.pdm.vital.data.AppDatabase;
import pt.ubi.di.pdm.vital.data.model.RegistoToma;

/**
 * Mantém no AlarmManager um alarme para a próxima toma por confirmar e outro
 * para o próximo lembrete de consulta.
 *
 * Não se agendam todas as tomas de uma vez. Basta a seguinte: quando ela tocar,
 * o {@link AlarmeReceiver} agenda a próxima, e assim sucessivamente — é isto que
 * torna os lembretes diários contínuos. Qualquer alteração às tomas (confirmar,
 * adiar, novo medicamento, suspender) volta a chamar {@link #reagendarAgora}, que
 * substitui o alarme anterior.
 *
 * Os horários vêm todos da tabela registo_tomas; aqui não se calcula nada.
 */
public final class AgendadorAlarmes {

    private static final String TAG = "AgendadorAlarmes";

    static final String ACAO_ALARME = "pt.ubi.di.pdm.vital.action.ALARME_TOMA";

    /** Hora a que o alarme estava marcado; o receiver avisa as tomas desde aí. */
    static final String EXTRA_MOMENTO = "momento";

    static final String ACAO_LEMBRETE_CONSULTA = "pt.ubi.di.pdm.vital.action.LEMBRETE_CONSULTA";

    private static final int PEDIDO_ALARME = 1000;
    private static final int PEDIDO_CONSULTA = 1001;

    /** Sem permissão de alarme exato, o sistema pode atrasar o aviso até este tempo. */
    private static final long JANELA_INEXATA_MS = 5 * 60 * 1000L;

    private AgendadorAlarmes() {
    }

    /** Versão assíncrona, para chamar a partir da thread principal. */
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

    /**
     * Agenda os dois alarmes — o da próxima toma pendente e o do próximo lembrete
     * de consulta — ou cancela o que não tiver nada para avisar.
     * Faz leituras à base de dados: chamar fora da thread principal.
     */
    public static void reagendarAgora(Context contexto) {
        reagendarAgora(contexto, System.currentTimeMillis());
    }

    /**
     * Agenda os dois alarmes para depois de `depoisDe` — usado pelos receivers
     * com o mesmo timestamp `fim` da listagem para não perder eventos por milissegundos.
     */
    public static void reagendarAgora(Context contexto, long depoisDe) {
        Context app = contexto.getApplicationContext();
        AlarmManager alarmes = app.getSystemService(AlarmManager.class);
        if (alarmes == null) {
            return;
        }
        AppDatabase bd = AppDatabase.getInstance(app);

        // ---------- Medicação ----------
        RegistoToma proxima = bd.registoTomaDao().obterProximaParaAlarme(depoisDe);
        long quandoToma = proxima == null ? 0 : proxima.getDataPrevista();
        agendar(alarmes, intencao(app, AlarmeReceiver.class, ACAO_ALARME, PEDIDO_ALARME, quandoToma),
                quandoToma);

        // ---------- Consultas ----------
        long quandoConsulta = LembretesConsulta.proximoMomento(
                bd.consultaDao().listarFuturas(depoisDe), depoisDe);
        agendar(alarmes, intencao(app, LembreteConsultaReceiver.class, ACAO_LEMBRETE_CONSULTA,
                PEDIDO_CONSULTA, quandoConsulta), quandoConsulta);

        Log.d(TAG, "Próxima toma: " + quandoToma + " · próximo lembrete de consulta: "
                + quandoConsulta);
    }

    /** quando = 0 cancela o alarme. */
    private static void agendar(AlarmManager alarmes, PendingIntent intencao, long quando) {
        if (quando == 0) {
            alarmes.cancel(intencao);
        } else if (podeAgendarExato(alarmes)) {
            // AllowWhileIdle: toca mesmo com o telemóvel em Doze, de ecrã apagado.
            alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, intencao);
        } else {
            alarmes.setWindow(AlarmManager.RTC_WAKEUP, quando, JANELA_INEXATA_MS, intencao);
        }
    }

    private static boolean podeAgendarExato(AlarmManager alarmes) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms();
    }

    /**
     * Há só um PendingIntent por tipo de alarme (mesmo código de pedido e mesma ação),
     * por isso agendar outro substitui o anterior em vez de os acumular.
     */
    private static PendingIntent intencao(Context contexto, Class<?> receiver, String acao,
                                          int pedido, long momento) {
        Intent intent = new Intent(contexto, receiver)
                .setAction(acao)
                .putExtra(EXTRA_MOMENTO, momento);
        return PendingIntent.getBroadcast(contexto, pedido, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
