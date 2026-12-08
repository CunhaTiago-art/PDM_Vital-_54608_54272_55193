package pt.ubi.di.pdm.vital;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import pt.ubi.di.pdm.vital.alarmes.AgendadorAlarmes;
import pt.ubi.di.pdm.vital.alarmes.NotificacoesConsulta;
import pt.ubi.di.pdm.vital.alarmes.NotificacoesToma;
import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.VitalRepository;
import pt.ubi.di.pdm.vital.data.remote.SincronizacaoFirebase;

/**
 * Classe de arranque da aplicação.
 *
 * Põe a base de dados local em dia (fecha consultas que já passaram, marca as
 * tomas que ficaram por confirmar e gera as tomas dos próximos dias), liga os
 * alarmes da medicação e liga a sincronização do chat com a nuvem, se houver um
 * código de família definido.
 *
 * Sem código de família, ou sem rede, a app funciona na mesma: tudo o que
 * importa está no Room, no telemóvel.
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

        // Alarmes: tem de ficar ligado antes de atualizarEstados(), que já reagenda.
        NotificacoesToma.criarCanal(this);
        NotificacoesConsulta.criarCanal(this);
        VitalRepository.setAgendador(registoTratado -> {
            if (registoTratado != 0) {
                NotificacoesToma.cancelar(this, registoTratado);
            }
            AgendadorAlarmes.reagendarAgora(this);
        });

        sessao = new SessionManager(this);
        repositorio = new VitalRepository(this);
        repositorio.atualizarEstados();

        sincronizacao = new SincronizacaoFirebase(this);
        VitalRepository.setSincronizador(sincronizacao::enviarPendentes);

        // Otimização de bateria: a sincronização (Firebase) só escuta enquanto a app está em primeiro plano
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

    /** Repositório partilhado, para as activities não criarem um por cada ecrã. */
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
