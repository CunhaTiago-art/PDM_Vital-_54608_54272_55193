package pt.ubi.di.pdm.vital.alarmes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import pt.ubi.di.pdm.vital.data.AppDatabase;

/** Repõe os alarmes após reinício do telemóvel, atualização da app ou mudança de hora. */
public class ArranqueReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context contexto, Intent intent) {
        Context app = contexto.getApplicationContext();
        PendingResult pendente = goAsync();
        AppDatabase.EXECUTOR.execute(() -> {
            try {
                AgendadorAlarmes.forcarReagendamentoAgora(app);
                AgendadorChat.atualizarAgendamento(app);
            } catch (Exception e) {
                Log.e("ArranqueReceiver", "Falha ao reagendar depois de " + intent.getAction(), e);
            } finally {
                pendente.finish();
            }
        });
    }
}
