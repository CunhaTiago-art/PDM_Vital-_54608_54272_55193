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
                long fim = Math.max(System.currentTimeMillis(), momento);
                long inicio = momento - FOLGA_MS;
                List<Consulta> futuras = AppDatabase.getInstance(app).consultaDao()
                        .listarFuturas(fim);
                for (Consulta consulta : LembretesConsulta.porAvisar(futuras, inicio, fim)) {
                    NotificacoesConsulta.mostrar(app, consulta);
                }
                AgendadorAlarmes.reagendarAgora(app, fim);
            } catch (Exception e) {
                Log.e("LembreteConsulta", "Falha ao tratar o lembrete", e);
            } finally {
                pendente.finish();
            }
        });
    }
}
