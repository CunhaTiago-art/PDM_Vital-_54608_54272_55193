package pt.ubi.di.pdm.vital.ui.comunidade;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import java.util.List;

import pt.ubi.di.pdm.vital.data.VitalRepository;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.MetricaSaude;
import pt.ubi.di.pdm.vital.data.model.TipoMetrica;

/** Contadores, identidade e gestão da rede de apoio no ecrã Comunidade. */
public class ComunidadeViewModel extends AndroidViewModel {

    private final VitalRepository repositorio;
    private final LiveData<Membro> idoso;
    private final LiveData<List<Membro>> rede;
    private final LiveData<Integer> mensagensPorLer;
    private final LiveData<Integer> consultasFuturas;
    private final LiveData<MetricaSaude> ultimoBatimento;

    public ComunidadeViewModel(@NonNull Application aplicacao) {
        super(aplicacao);
        repositorio = new VitalRepository(aplicacao);
        idoso = repositorio.observarIdoso();
        rede = repositorio.observarRedeDeApoio();
        // As próprias mensagens não contam como por ler.
        mensagensPorLer = repositorio.contarMensagensPorLer(repositorio.getSessao().getMembroId());
        consultasFuturas = repositorio.contarConsultasFuturas();
        ultimoBatimento = repositorio.observarUltimaMetrica(TipoMetrica.BATIMENTO);
    }

    public LiveData<Membro> getIdoso() {
        return idoso;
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

    public void guardarMembro(Membro membro) {
        repositorio.guardarMembro(membro);
    }

    public void apagarMembro(Membro membro) {
        repositorio.apagarMembro(membro);
    }
}
