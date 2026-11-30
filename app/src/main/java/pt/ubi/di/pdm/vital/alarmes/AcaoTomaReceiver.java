package pt.ubi.di.pdm.vital.alarmes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import pt.ubi.di.pdm.vital.AlertaAlarmeActivity;
import pt.ubi.di.pdm.vital.VitalApp;
import pt.ubi.di.pdm.vital.data.AppDatabase;
import pt.ubi.di.pdm.vital.data.VitalRepository;

/**
 * Botões "JÁ TOMEI" e "ADIAR" da própria notificação, sem abrir a app.
 *
 * Passa pelo repositório, como os ecrãs: é lá que se calcula o atraso e é de lá
 * que parte o reagendamento do alarme seguinte.
 */
public class AcaoTomaReceiver extends BroadcastReceiver {

    static final String ACAO_TOMEI = "pt.ubi.di.pdm.vital.action.TOMEI";
    static final String ACAO_ADIAR = "pt.ubi.di.pdm.vital.action.ADIAR";

    @Override
    public void onReceive(Context contexto, Intent intent) {
        long registoId = intent.getLongExtra(AlertaAlarmeActivity.EXTRA_REGISTO_ID, 0L);
        if (registoId == 0) {
            return;
        }
        NotificacoesToma.cancelar(contexto, registoId);

        VitalRepository repositorio = ((VitalApp) contexto.getApplicationContext()).getRepositorio();
        if (ACAO_TOMEI.equals(intent.getAction())) {
            repositorio.marcarComoTomada(registoId);
        } else if (ACAO_ADIAR.equals(intent.getAction())) {
            repositorio.adiarToma(registoId, AlertaAlarmeActivity.MINUTOS_ADIAR);
        }

        // O executor só tem uma thread: esta tarefa corre depois da escrita acima,
        // por isso o receiver fica vivo até a toma estar gravada e o alarme reagendado.
        PendingResult pendente = goAsync();
        AppDatabase.EXECUTOR.execute(pendente::finish);
    }
}
