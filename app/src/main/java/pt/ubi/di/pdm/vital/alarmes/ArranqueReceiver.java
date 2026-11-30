package pt.ubi.di.pdm.vital.alarmes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import pt.ubi.di.pdm.vital.data.AppDatabase;

/**
 * Volta a pôr o alarme depois de o telemóvel reiniciar.
 *
 * O AlarmManager esquece todos os alarmes quando o aparelho desliga, e também
 * quando a app é atualizada ou a hora/fuso do sistema muda. Sem este receiver,
 * os lembretes paravam até o idoso voltar a abrir a app.
 */
public class ArranqueReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context contexto, Intent intent) {
        Context app = contexto.getApplicationContext();
        PendingResult pendente = goAsync();
        AppDatabase.EXECUTOR.execute(() -> {
            try {
                AgendadorAlarmes.reagendarAgora(app);
            } catch (Exception e) {
                Log.e("ArranqueReceiver", "Falha ao reagendar depois de " + intent.getAction(), e);
            } finally {
                pendente.finish();
            }
        });
    }
}
