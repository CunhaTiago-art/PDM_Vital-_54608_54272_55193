package pt.ubi.di.pdm.vital.alarmes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;

import pt.ubi.di.pdm.vital.VitalApp;
import pt.ubi.di.pdm.vital.data.SessionManager;

/**
 * Chamado periodicamente pelo AlarmManager em segundo plano para verificar
 * se chegaram novas mensagens no chat da família quando a app está fechada.
 * Aplica recuo progressivo quando não há novidades ou não existe ligação à rede.
 */
public class VerificadorChatReceiver extends BroadcastReceiver {

    private static final String TAG = "VerificadorChatReceiver";
    /** Limite rígido inferior aos 10 s do BroadcastReceiver para nunca causar ANR. */
    private static final long TIMEOUT_MS = 7_000L;

    @Override
    public void onReceive(Context contexto, Intent intent) {
        Context app = contexto.getApplicationContext();
        SessionManager sessao = new SessionManager(app);
        if (!AgendadorChat.deveAgendar(sessao.temFamilia(),
                sessao.isNotificacoesAtivas(),
                NotificacoesToma.temPermissaoNotificacoes(app))) {
            AgendadorChat.cancelar(app);
            return;
        }

        if (!(app instanceof VitalApp)) {
            return;
        }
        VitalApp vitalApp = (VitalApp) app;

        // Com a app aberta, as escutas em tempo real já tratam do chat: não manter polling.
        if (VitalApp.estaEmPrimeiroPlano()) {
            vitalApp.getSincronizacao().iniciar();
            AgendadorChat.cancelar(app);
            return;
        }

        final int tentativas = intent == null
                ? 0 : intent.getIntExtra(AgendadorChat.EXTRA_TENTATIVAS, 0);

        // Sem internet recua logo para intervalos mais longos sem acordar o Firestore.
        if (!temLigacaoInternet(app)) {
            AgendadorChat.agendarProxima(app, Math.max(2, tentativas + 1));
            return;
        }

        final PendingResult pendente = goAsync();
        final AtomicBoolean concluido = new AtomicBoolean(false);

        final Runnable finalizarSemNovas = () -> {
            if (concluido.compareAndSet(false, true)) {
                AgendadorChat.agendarProxima(app, tentativas + 1);
                concluirSeguro(pendente);
            }
        };

        try {
            vitalApp.getSincronizacao().verificarMensagensEmSegundoPlano(TIMEOUT_MS, recebeuNovas -> {
                if (concluido.compareAndSet(false, true)) {
                    AgendadorChat.agendarProxima(app, recebeuNovas ? 0 : tentativas + 1);
                    concluirSeguro(pendente);
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Falha ao iniciar verificação do chat em segundo plano", e);
            finalizarSemNovas.run();
        }
    }

    private static void concluirSeguro(PendingResult pendente) {
        try {
            pendente.finish();
        } catch (Exception e) {
            Log.w(TAG, "Erro ao concluir broadcast do chat", e);
        }
    }

    private static boolean temLigacaoInternet(Context contexto) {
        try {
            ConnectivityManager cm = contexto.getSystemService(ConnectivityManager.class);
            if (cm == null) {
                return true;
            }
            Network rede = cm.getActiveNetwork();
            if (rede == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(rede);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (SecurityException e) {
            return true;
        }
    }
}
