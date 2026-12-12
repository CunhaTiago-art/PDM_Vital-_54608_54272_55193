package pt.ubi.di.pdm.vital.ui.consultas;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import java.util.List;

import pt.ubi.di.pdm.vital.VitalApp;
import pt.ubi.di.pdm.vital.data.VitalRepository;
import pt.ubi.di.pdm.vital.data.model.Consulta;
import pt.ubi.di.pdm.vital.data.model.ConsultaComAcompanhante;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.TipoMensagem;

/** Liga os ecrãs de Consultas e Marcar Consulta à base de dados. */
public class ConsultasViewModel extends AndroidViewModel {

    private final VitalRepository repositorio;
    private final LiveData<ConsultaComAcompanhante> proxima;
    private final LiveData<List<ConsultaComAcompanhante>> futuras;
    private final LiveData<List<ConsultaComAcompanhante>> passadas;
    private final LiveData<List<Membro>> rede;

    public ConsultasViewModel(@NonNull Application aplicacao) {
        super(aplicacao);
        repositorio = VitalApp.obterRepositorio(aplicacao);
        futuras = repositorio.observarConsultasFuturasDetalhadas();
        // Evita uma consulta SQL duplicada: a próxima consulta é o primeiro elemento das futuras.
        proxima = Transformations.map(futuras, lista ->
                (lista == null || lista.isEmpty()) ? null : lista.get(0));
        passadas = repositorio.observarConsultasPassadasDetalhadas();
        rede = repositorio.observarRedeDeApoioAtiva();
    }

    public LiveData<ConsultaComAcompanhante> getProxima() {
        return proxima;
    }

    public LiveData<List<ConsultaComAcompanhante>> getFuturas() {
        return futuras;
    }

    public LiveData<List<ConsultaComAcompanhante>> getPassadas() {
        return passadas;
    }

    /** Quem pode acompanhar: a rede de apoio, sem o próprio idoso. */
    public LiveData<List<Membro>> getRede() {
        return rede;
    }

    /** A consulta que o ecrã de edição vai preencher. */
    public LiveData<Consulta> observarUma(long id) {
        return repositorio.observarConsulta(id);
    }

    public void guardar(Consulta consulta) {
        repositorio.guardarConsulta(consulta);
    }

    /**
     * "Avisar todos" é uma mensagem no chat da família.
     *
     * É o único caminho que chega aos outros telemóveis: os lembretes de
     * consulta são alarmes locais e só tocam neste aparelho. Sem código de
     * família a mensagem fica no chat local e sobe quando houver ligação.
     */
    public void avisarFamilia(String texto) {
        long autor = repositorio.getSessao().getMembroId();
        if (autor != 0 && texto != null && !texto.trim().isEmpty()) {
            repositorio.enviarMensagem(autor, texto.trim(), TipoMensagem.TEXTO, null);
        }
    }

    public void apagar(Consulta consulta) {
        repositorio.apagarConsulta(consulta);
    }
}
