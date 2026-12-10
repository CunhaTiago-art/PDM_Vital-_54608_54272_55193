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
 * Mostra as notificações pendentes no intervalo e encadeia o alarme seguinte.
 */
public class AlarmeReceiver extends BroadcastReceiver {

    private static final String TAG = "AlarmeReceiver";
    private static final long FOLGA_MS = 60 * 1000L;
    /** Só volta a gerar o calendário de 14 dias quando restarem menos de 3 dias. */
    private static final long MARGEM_REGENERACAO_MS = 3L * 24 * 60 * 60 * 1000L;

    @Override
    public void onReceive(Context contexto, Intent intent) {
        Context app = contexto.getApplicationContext();
        long agora = System.currentTimeMillis();
        long momento = intent.getLongExtra(AgendadorAlarmes.EXTRA_MOMENTO, agora);

        PendingResult pendente = goAsync();
        AppDatabase.EXECUTOR.execute(() -> {
            try {
                AppDatabase bd = AppDatabase.getInstance(app);
                Long ultimaGerada = bd.registoTomaDao().obterUltimaDataGerada();
                if (ultimaGerada == null || ultimaGerada < agora + MARGEM_REGENERACAO_MS) {
                    GeradorDeTomas.gerar(bd);
                }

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
