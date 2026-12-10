package pt.ubi.di.pdm.vital;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import pt.ubi.di.pdm.vital.alarmes.AgendadorAlarmes;
import pt.ubi.di.pdm.vital.alarmes.NotificacoesChat;
import pt.ubi.di.pdm.vital.alarmes.NotificacoesConsulta;
import pt.ubi.di.pdm.vital.alarmes.NotificacoesToma;
import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.VitalRepository;
import pt.ubi.di.pdm.vital.data.remote.SincronizacaoFirebase;
import pt.ubi.di.pdm.vital.util.FotosUtil;

/**
 * Classe de arranque da aplicação.
 * Inicializa canais de notificação, alarmes, repositório partilhado e sincronização
 * controlada pelo ciclo de vida (pausa rede em segundo plano para poupar bateria).
 */
public class VitalApp extends Application {

    private VitalRepository repositorio;
    private SincronizacaoFirebase sincronizacao;
    private SessionManager sessao;

    private int activityReferences = 0;
    private boolean isActivityChangingConfigurations = false;

    @Override
    public void onCreate() {
        super.onCreate();

        NotificacoesToma.criarCanal(this);
        NotificacoesConsulta.criarCanal(this);
        NotificacoesChat.criarCanal(this);
        VitalRepository.setAgendador(registoTratado -> {
            if (registoTratado != 0) {
                NotificacoesToma.cancelar(this, registoTratado);
            }
            AgendadorAlarmes.reagendarAgora(this);
        });

        repositorio = new VitalRepository(this);
        sessao = repositorio.getSessao();
        repositorio.atualizarEstados();

        sincronizacao = new SincronizacaoFirebase(this, repositorio, sessao);
        VitalRepository.setSincronizador(new VitalRepository.Sincronizador() {
            @Override
            public void enviarPendentes() {
                sincronizacao.enviarPendentes();
            }

            @Override
            public void publicarPerfilFamilia() {
                sincronizacao.publicarPerfilFamilia();
            }

            @Override
            public void publicarRemocaoMembro(String uid, String nome) {
                sincronizacao.publicarRemocaoMembro(uid, nome);
            }
        });

        // Pausa escutas e rede do Firestore em segundo plano para reduzir drenagem de bateria.
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityStarted(@NonNull Activity activity) {
                if (++activityReferences == 1 && !isActivityChangingConfigurations) {
                    sincronizacao.iniciar();
                }
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
                isActivityChangingConfigurations = activity.isChangingConfigurations();
                if (--activityReferences == 0 && !isActivityChangingConfigurations) {
                    sincronizacao.parar();
                }
            }

            @Override public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {}
            @Override public void onActivityResumed(@NonNull Activity activity) {}
            @Override public void onActivityPaused(@NonNull Activity activity) {}
            @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {}
            @Override public void onActivityDestroyed(@NonNull Activity activity) {}
        });
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            FotosUtil.limparCache();
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        FotosUtil.limparCache();
    }

    /** Reutiliza o repositório partilhado da aplicação em todos os ViewModels. */
    public static VitalRepository obterRepositorio(Application aplicacao) {
        if (aplicacao instanceof VitalApp) {
            VitalRepository partilhado = ((VitalApp) aplicacao).getRepositorio();
            if (partilhado != null) {
                return partilhado;
            }
        }
        return new VitalRepository(aplicacao);
    }

    public VitalRepository getRepositorio() {
        return repositorio;
    }

    public SincronizacaoFirebase getSincronizacao() {
        return sincronizacao;
    }

    public SessionManager getSessao() {
        return sessao;
    }
}
