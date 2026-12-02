package pt.ubi.di.pdm.vital.alarmes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.util.List;

import pt.ubi.di.pdm.vital.data.AppDatabase;
import pt.ubi.di.pdm.vital.data.GeradorDeTomas;
import pt.ubi.di.pdm.vital.data.model.TomaDeHoje;

/**
 * Chamado pelo AlarmManager à hora de uma toma.
 *
 * 1. Garante que há tomas geradas para os próximos dias, mesmo que a app não
 *    seja aberta há muito tempo (sem isto os alarmes acabavam ao fim de 14 dias).
 * 2. Mostra uma notificação por cada toma pendente entre a hora marcada e agora.
 * 3. Agenda o alarme da toma seguinte.
 */
public class AlarmeReceiver extends BroadcastReceiver {

    private static final String TAG = "AlarmeReceiver";

    /** Folga para trás, para não perder uma toma marcada no mesmo minuto. */
    private static final long FOLGA_MS = 60 * 1000L;

    @Override
    public void onReceive(Context contexto, Intent intent) {
        Context app = contexto.getApplicationContext();
        long agora = System.currentTimeMillis();
        long momento = intent.getLongExtra(AgendadorAlarmes.EXTRA_MOMENTO, agora);

        // A leitura à base de dados não pode ser feita na thread principal;
        // goAsync() mantém o receiver vivo até ela terminar.
        PendingResult pendente = goAsync();
        AppDatabase.EXECUTOR.execute(() -> {
            try {
                AppDatabase bd = AppDatabase.getInstance(app);
                GeradorDeTomas.gerar(bd);

                long fim = Math.max(System.currentTimeMillis(), momento);
                long inicio = momento - FOLGA_MS;
                List<TomaDeHoje> tomas = bd.registoTomaDao().listarPorAvisar(inicio, fim);
                for (TomaDeHoje toma : tomas) {
                    NotificacoesToma.mostrar(app, toma);
                }

                AgendadorAlarmes.reagendarAgora(app, fim);
            } catch (Exception e) {
                Log.e(TAG, "Falha ao tratar o alarme", e);
            } finally {
                pendente.finish();
            }
        });
    }
}
