package pt.ubi.di.pdm.vital.ui.dashboard;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.util.List;

import pt.ubi.di.pdm.vital.VitalApp;
import pt.ubi.di.pdm.vital.data.VitalRepository;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.MensagemComAutor;
import pt.ubi.di.pdm.vital.data.model.TomaDeHoje;

/** Liga o dashboard à base de dados: próxima toma, tomas de hoje, perfis e notificações do chat. */
public class DashboardViewModel extends AndroidViewModel {

    private final VitalRepository repositorio;
    private final LiveData<TomaDeHoje> proximaToma;
    private final LiveData<List<TomaDeHoje>> tomasDeHoje;
    private final LiveData<Membro> idoso;
    private final LiveData<Membro> cuidador;
    private final MutableLiveData<Long> meuId;
    private final LiveData<Integer> mensagensPorLer;
    private final LiveData<MensagemComAutor> ultimaMensagemPorLer;

    public DashboardViewModel(@NonNull Application aplicacao) {
        super(aplicacao);
        repositorio = VitalApp.obterRepositorio(aplicacao);
        proximaToma = repositorio.observarProximaToma();
        tomasDeHoje = repositorio.observarTomasDeHoje();
        idoso = repositorio.observarIdoso();
        cuidador = repositorio.observarCuidador();
        meuId = new MutableLiveData<>(repositorio.getSessao().getMembroId());
        mensagensPorLer = Transformations.switchMap(meuId, repositorio::contarMensagensPorLer);
        ultimaMensagemPorLer = Transformations.switchMap(meuId, repositorio::observarUltimaMensagemPorLer);
    }

    public LiveData<TomaDeHoje> getProximaToma() {
        return proximaToma;
    }

    /** Uma toma concreta, para o ecrã de alarme aberto pela notificação. */
    public LiveData<TomaDeHoje> getToma(long registoId) {
        return repositorio.observarToma(registoId);
    }

    public LiveData<List<TomaDeHoje>> getTomasDeHoje() {
        return tomasDeHoje;
    }

    public LiveData<Membro> getIdoso() {
        return idoso;
    }

    public LiveData<Membro> getCuidador() {
        return cuidador;
    }

    public LiveData<Integer> getMensagensPorLer() {
        return mensagensPorLer;
    }

    public LiveData<MensagemComAutor> getUltimaMensagemPorLer() {
        return ultimaMensagemPorLer;
    }

    /** Atualiza o id da sessão para recalcular as mensagens por ler após login/troca de perfil. */
    public void atualizarSessao() {
        long atual = repositorio.getSessao().getMembroId();
        Long guardado = meuId.getValue();
        if (guardado == null || guardado != atual) {
            meuId.setValue(atual);
        }
    }

    /** Verdadeiro quando a toma já pode ser confirmada (não falta mais de meia hora). */
    public boolean podeConfirmar(TomaDeHoje toma) {
        return toma != null && VitalRepository.estaNaHora(toma.registo.getDataPrevista());
    }

    /** Botão "JÁ TOMEI": grava a confirmação com a hora a que foi mesmo tomada. */
    public void confirmar(long registoId) {
        repositorio.marcarComoTomada(registoId);
    }

    /**
     * Atalho SOS: lê o contacto principal uma só vez. O resultado chega fora
     * da thread principal — quem chama tem de voltar à interface com runOnUiThread.
     */
    public void obterContactoPrincipal(VitalRepository.Resultado<Membro> resultado) {
        repositorio.obterContactoPrincipal(resultado);
    }

    /** Botão "ADIAR 10 MINUTOS" do ecrã de alarme. */
    public void adiar(long registoId, int minutos) {
        repositorio.adiarToma(registoId, minutos);
    }
}
