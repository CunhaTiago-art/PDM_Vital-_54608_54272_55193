package pt.ubi.di.pdm.vital.ui.duvidas;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.util.List;

import pt.ubi.di.pdm.vital.VitalApp;
import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.VitalRepository;
import pt.ubi.di.pdm.vital.data.model.CategoriaDuvida;
import pt.ubi.di.pdm.vital.data.model.DuvidaResumo;

/** Liga o ecrã de Ajuda à base de dados (pesquisa aplicada no SQL). */
public class DuvidasViewModel extends AndroidViewModel {

    private final VitalRepository repositorio;
    private final SessionManager sessao;
    private final MutableLiveData<String> pesquisa = new MutableLiveData<>("");
    private final LiveData<List<DuvidaResumo>> duvidas;

    public DuvidasViewModel(@NonNull Application aplicacao) {
        super(aplicacao);
        repositorio = VitalApp.obterRepositorio(aplicacao);
        sessao = repositorio.getSessao();
        duvidas = Transformations.switchMap(pesquisa,
                termo -> repositorio.observarDuvidas(null, termo));
    }

    public LiveData<List<DuvidaResumo>> getDuvidas() {
        return duvidas;
    }

    public void pesquisar(String texto) {
        String limpo = texto == null ? "" : texto;
        if (!limpo.equals(pesquisa.getValue())) {
            pesquisa.setValue(limpo);
        }
    }

    public void criarDuvida(String titulo) {
        long autor = sessao.getMembroId();
        if (autor != 0 && titulo != null && !titulo.trim().isEmpty()) {
            repositorio.criarDuvida(autor, titulo.trim(), null, CategoriaDuvida.OUTRO);
        }
    }

    public void marcarResolvida(long duvidaId) {
        repositorio.marcarDuvidaResolvida(duvidaId);
    }

    public boolean temAutor() {
        return sessao.getMembroId() != 0;
    }
}
