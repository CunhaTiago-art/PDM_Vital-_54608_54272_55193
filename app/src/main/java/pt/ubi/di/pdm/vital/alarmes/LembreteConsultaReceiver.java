package pt.ubi.di.pdm.vital.alarmes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.util.List;

import pt.ubi.di.pdm.vital.data.AppDatabase;
import pt.ubi.di.pdm.vital.data.model.Consulta;

/**
 * Chamado pelo AlarmManager à hora do lembrete de uma consulta.
 * Avisa as consultas cujo lembrete calhou agora e agenda o seguinte.
 */
public class LembreteConsultaReceiver extends BroadcastReceiver {

    private static final long FOLGA_MS = 60 * 1000L;

    @Override
    public void onReceive(Context contexto, Intent intent) {
        Context app = contexto.getApplicationContext();
        long agora = System.currentTimeMillis();
        long momento = intent.getLongExtra(AgendadorAlarmes.EXTRA_MOMENTO, agora);

        PendingResult pendente = goAsync();
        AppDatabase.EXECUTOR.execute(() -> {
            try {
                List<Consulta> futuras = AppDatabase.getInstance(app).consultaDao()
                        .listarFuturas(agora);
                long inicio = Math.min(momento, agora) - FOLGA_MS;
                for (Consulta consulta : LembretesConsulta.porAvisar(futuras, inicio, agora)) {
                    NotificacoesConsulta.mostrar(app, consulta);
                }
                AgendadorAlarmes.reagendarAgora(app);
            } catch (Exception e) {
                Log.e("LembreteConsulta", "Falha ao tratar o lembrete", e);
            } finally {
                pendente.finish();
            }
        });
    }
}
