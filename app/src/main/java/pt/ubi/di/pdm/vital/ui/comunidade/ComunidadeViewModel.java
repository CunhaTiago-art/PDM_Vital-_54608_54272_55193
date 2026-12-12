package pt.ubi.di.pdm.vital.ui.comunidade;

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
import pt.ubi.di.pdm.vital.data.model.MetricaSaude;
import pt.ubi.di.pdm.vital.data.model.TipoMetrica;

/** Contadores, identidade (Idoso e Cuidador) e gestão da rede de apoio no ecrã Comunidade. */
public class ComunidadeViewModel extends AndroidViewModel {

    private final VitalRepository repositorio;
    private final LiveData<Membro> idoso;
    private final LiveData<Membro> cuidador;
    private final LiveData<List<Membro>> rede;
    private final MutableLiveData<Long> meuId;
    private final LiveData<Integer> mensagensPorLer;
    private final LiveData<Integer> consultasFuturas;
    private final LiveData<MetricaSaude> ultimoBatimento;

    public ComunidadeViewModel(@NonNull Application aplicacao) {
        super(aplicacao);
        repositorio = VitalApp.obterRepositorio(aplicacao);
        idoso = repositorio.observarIdoso();
        cuidador = repositorio.observarCuidador();
        rede = repositorio.observarRedeDeApoio();
        meuId = new MutableLiveData<>(repositorio.getSessao().getMembroId());
        // As próprias mensagens não contam como por ler.
        mensagensPorLer = Transformations.switchMap(meuId, repositorio::contarMensagensPorLer);
        consultasFuturas = repositorio.contarConsultasFuturas();
        ultimoBatimento = repositorio.observarUltimaMetrica(TipoMetrica.BATIMENTO);
    }

    public LiveData<Membro> getIdoso() {
        return idoso;
    }

    public LiveData<Membro> getCuidador() {
        return cuidador;
    }

    public LiveData<List<Membro>> getRede() {
        return rede;
    }

    public LiveData<Integer> getMensagensPorLer() {
        return mensagensPorLer;
    }

    public LiveData<Integer> getConsultasFuturas() {
        return consultasFuturas;
    }

    public LiveData<MetricaSaude> getUltimoBatimento() {
        return ultimoBatimento;
    }

    public void atualizarSessao() {
        long atual = repositorio.getSessao().getMembroId();
        Long guardado = meuId.getValue();
        if (guardado == null || guardado != atual) {
            meuId.setValue(atual);
        }
    }

    public void guardarMembro(Membro membro) {
        repositorio.guardarMembro(membro);
    }

    public void apagarMembro(Membro membro) {
        repositorio.apagarMembro(membro);
    }

    public void atualizarPerfisIdentificacao(String nomeIdoso, String descricaoIdoso,
                                             String nomeCuidador, String descricaoCuidador) {
        repositorio.atualizarPerfisIdentificacao(
                nomeIdoso, descricaoIdoso, nomeCuidador, descricaoCuidador);
    }

    public void atualizarFotoPerfil(boolean paraCuidador, String novoCaminho) {
        repositorio.atualizarFotoPerfil(paraCuidador, novoCaminho);
    }
}
