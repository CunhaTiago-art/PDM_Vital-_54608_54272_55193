package pt.ubi.di.pdm.vital;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import pt.ubi.di.pdm.vital.alarmes.AgendadorAlarmes;
import pt.ubi.di.pdm.vital.alarmes.AgendadorChat;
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
 * controlada pelo ciclo de vida (em primeiro plano mantém escutas em tempo real;
 * em segundo plano/fechada pausa a rede contínua e delega a verificação periódica ao AgendadorChat).
 */
public class VitalApp extends Application {

    /**
     * Margem curta antes de desligar as escutas em segundo plano: deixa terminar
     * envios acabados de fazer e evita reconexões desnecessárias ao abrir a câmara/galeria.
     */
    private static final long ATRASO_PARAGEM_SYNC_MS = 5_000L;

    private static volatile boolean emPrimeiroPlano;

    private VitalRepository repositorio;
    private SincronizacaoFirebase sincronizacao;
    private SessionManager sessao;

    private final Handler handlerPrincipal = new Handler(Looper.getMainLooper());
    private final Runnable tarefaPararSync = () -> {
        if (!emPrimeiroPlano && sincronizacao != null) {
            sincronizacao.parar();
        }
    };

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

        // Em primeiro plano usa escutas em tempo real; em segundo plano/fechada fecha a ligação
        // contínua e mantém o AgendadorChat ativo para entregar notificações do chat.
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityStarted(@NonNull Activity activity) {
                if (++activityReferences == 1 && !isActivityChangingConfigurations) {
                    emPrimeiroPlano = true;
                    handlerPrincipal.removeCallbacks(tarefaPararSync);
                    AgendadorChat.cancelar(VitalApp.this);
                    sincronizacao.iniciar();
                }
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
                isActivityChangingConfigurations = activity.isChangingConfigurations();
                if (--activityReferences == 0 && !isActivityChangingConfigurations) {
                    emPrimeiroPlano = false;
                    AgendadorChat.agendarAposSegundoPlano(VitalApp.this);
                    handlerPrincipal.removeCallbacks(tarefaPararSync);
                    handlerPrincipal.postDelayed(tarefaPararSync, ATRASO_PARAGEM_SYNC_MS);
                }
            }

            @Override public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {}
            @Override public void onActivityResumed(@NonNull Activity activity) {}
            @Override public void onActivityPaused(@NonNull Activity activity) {}
            @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {}
            @Override public void onActivityDestroyed(@NonNull Activity activity) {}
        });
    }

    /** Verdadeiro enquanto pelo menos uma Activity da app está visível em primeiro plano. */
    public static boolean estaEmPrimeiroPlano() {
        return emPrimeiroPlano;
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
}
