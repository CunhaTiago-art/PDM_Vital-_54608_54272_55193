package pt.ubi.di.pdm.vital.data.remote;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.di.pdm.vital.alarmes.NotificacoesChat;
import pt.ubi.di.pdm.vital.data.AppDatabase;
import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.VitalRepository;
import pt.ubi.di.pdm.vital.data.dao.ChatDao;
import pt.ubi.di.pdm.vital.data.dao.ComunidadeDao;
import pt.ubi.di.pdm.vital.data.dao.MembroDao;
import pt.ubi.di.pdm.vital.data.model.CategoriaDuvida;
import pt.ubi.di.pdm.vital.data.model.Duvida;
import pt.ubi.di.pdm.vital.data.model.MensagemChat;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.PapelMembro;
import pt.ubi.di.pdm.vital.data.model.Resposta;
import pt.ubi.di.pdm.vital.data.model.TipoMensagem;

/**
 * Sincroniza com o Firestore apenas comunicação familiar e identificação não clínica:
 * mensagens de chat, ajuda/dúvidas, respostas, perfil da família e removidos do grupo.
 *
 * Os dados clínicos (medicação, tomas, métricas, consultas e notas) ficam apenas no Room.
 * A rede do Firestore é ligada em primeiro plano e desligada em segundo plano para poupar bateria.
 */
public class SincronizacaoFirebase {

    private static final String TAG = "SincronizacaoFirebase";

    private static final String COL_FAMILIAS = "familias";
    private static final String COL_MENSAGENS = "mensagens";
    private static final String COL_DUVIDAS = "duvidas";
    private static final String COL_RESPOSTAS = "respostas";
    private static final String COL_PERFIL = "perfil";
    private static final String DOC_INFO_PERFIL = "info";
    private static final String COL_REMOVIDOS = "removidos";

    private final Context appContext;
    private final AppDatabase bd;
    private final VitalRepository repositorio;
    private final SessionManager sessao;
    private final ChatDao chatDao;
    private final ComunidadeDao comunidadeDao;
    private final MembroDao membroDao;

    private final FirebaseFirestore nuvem;
    private final FirebaseAuth autenticacao;
    private final List<ListenerRegistration> escutas = new ArrayList<>();
    private final Map<String, List<DocumentSnapshot>> respostasEmEspera = new HashMap<>();

    private volatile boolean ativa;
    private int geracao;

    public SincronizacaoFirebase(Context context) {
        this(context, new VitalRepository(context), new SessionManager(context));
    }

    public SincronizacaoFirebase(Context context, VitalRepository repositorioPartilhado,
                                 SessionManager sessaoPartilhada) {
        appContext = context.getApplicationContext();
        bd = AppDatabase.getInstance(appContext);
        repositorio = repositorioPartilhado;
        sessao = sessaoPartilhada;
        chatDao = bd.chatDao();
        comunidadeDao = bd.comunidadeDao();
        membroDao = bd.membroDao();
        nuvem = FirebaseFirestore.getInstance();
        autenticacao = FirebaseAuth.getInstance();
    }

    // ==================================================================
    //  Arranque e paragem
    // ==================================================================

    /** Liga a rede do Firestore e arranca as escutas quando existe código de família. */
    public synchronized void iniciar() {
        if (ativa) {
            return;
        }
        if (codigoSeguro() == null) {
            return;
        }

        nuvem.enableNetwork();
        final int geracaoAtual = ++geracao;
        FirebaseUser utilizador = autenticacao.getCurrentUser();
        if (utilizador != null) {
            arrancar(utilizador.getUid(), geracaoAtual);
        } else {
            autenticacao.signInAnonymously()
                    .addOnSuccessListener(resultado -> {
                        if (resultado.getUser() != null) {
                            arrancar(resultado.getUser().getUid(), geracaoAtual);
                        }
                    })
                    .addOnFailureListener(e ->
                            Log.e(TAG, "Falha na autenticação anónima", e));
        }
    }

    /** Fecha as escutas e desliga a rede do Firestore para poupar bateria em segundo plano. */
    public synchronized void parar() {
        geracao++;
        for (ListenerRegistration escuta : escutas) {
            escuta.remove();
        }
        escutas.clear();
        synchronized (respostasEmEspera) {
            respostasEmEspera.clear();
        }
        ativa = false;
        nuvem.disableNetwork();
    }

    /** Define o código de família e arranca a sincronização de seguida. */
    public void entrarNaFamilia(String codigo) {
        parar();
        sessao.setCodigoFamilia(codigo);
        iniciar();
    }

    private synchronized void arrancar(String uid, int geracaoEsperada) {
        if (geracaoEsperada != geracao || ativa || codigoSeguro() == null) {
            return;
        }
        ativa = true;
        sessao.setUidRemoto(uid);

        AppDatabase.EXECUTOR.execute(() -> {
            try {
                // Cola o uid ao membro local que já existe, em vez de criar outro.
                long meuId = sessao.getMembroId();
                if (meuId == 0) {
                    meuId = repositorio.garantirMembroLocal();
                    sessao.setMembroId(meuId);
                }
                Membro eu = membroDao.obterPorId(meuId);
                Membro donoAnterior = membroDao.obterPorUid(uid);
                if (eu != null && eu.getUidRemoto() == null && donoAnterior == null) {
                    membroDao.definirUid(meuId, uid);
                }
            } catch (Exception e) {
                Log.e(TAG, "Falha a ligar a identidade local à da nuvem", e);
            }
        });

        escutarRemovidos();
        escutarPerfilFamilia();
        escutarMensagens();
        escutarDuvidas();
        escutarRespostas();
        enviarPendentes();
    }

    /** Remove barras e espaços para nunca lançar IllegalArgumentException no Firestore. */
    private String codigoSeguro() {
        String codigo = sessao.getCodigoFamilia();
        if (codigo == null) {
            return null;
        }
        String limpo = codigo.replace("/", "").trim();
        return limpo.isEmpty() ? null : limpo;
    }

    private CollectionReference colecao(String nome) {
        return nuvem.collection(COL_FAMILIAS)
                .document(codigoSeguro())
                .collection(nome);
    }

    // ==================================================================
    //  Descarregar: o que os outros escreveram
    // ==================================================================

    private void escutarMensagens() {
        escutas.add(colecao(COL_MENSAGENS)
                .orderBy("dataHora", Query.Direction.ASCENDING)
                .addSnapshotListener((instantaneo, erro) -> {
                    if (erro != null || instantaneo == null) {
                        Log.e(TAG, "Falha a escutar as mensagens", erro);
                        return;
                    }
                    List<DocumentSnapshot> novas = new ArrayList<>();
                    for (DocumentChange alteracao : instantaneo.getDocumentChanges()) {
                        if (alteracao.getType() == DocumentChange.Type.ADDED) {
                            novas.add(alteracao.getDocument());
                        }
                    }
                    if (!novas.isEmpty()) {
                        AppDatabase.EXECUTOR.execute(() -> {
                            for (DocumentSnapshot doc : novas) {
                                guardarMensagemSincrono(doc);
                            }
                        });
                    }
                }));
    }

    private void guardarMensagemSincrono(DocumentSnapshot doc) {
        try {
            if (chatDao.obterPorIdRemoto(doc.getId()) != null) {
                return;
            }
            String uidAutor = doc.getString("autorUid");
            if (uidAutor == null || sessao.isUidBloqueadoChat(uidAutor)) {
                return;
            }
            String autorNome = doc.getString("autorNome");
            String texto = doc.getString("texto");
            long autorId = repositorio.garantirMembro(uidAutor,
                    autorNome, lerPapel(doc.getString("autorPapel")));

            boolean minhaMensagem = uidAutor.equals(sessao.getUidRemoto());
            MensagemChat mensagem = new MensagemChat();
            mensagem.setAutorId(autorId);
            mensagem.setTexto(texto);
            mensagem.setDataHora(lerData(doc, "dataHora"));
            mensagem.setTipo("VOZ".equals(doc.getString("tipo"))
                    ? TipoMensagem.VOZ : TipoMensagem.TEXTO);
            mensagem.setLida(minhaMensagem);
            mensagem.setIdRemoto(doc.getId());
            mensagem.setSincronizado(true);
            long idInserido = chatDao.inserir(mensagem);

            if (!minhaMensagem && idInserido > 0) {
                sessao.setUltimaMensagemNotificada(idInserido);
                NotificacoesChat.mostrar(appContext, autorNome, texto);
            }
        } catch (Exception e) {
            Log.e(TAG, "Falha ao guardar a mensagem recebida", e);
        }
    }

    private void escutarDuvidas() {
        escutas.add(colecao(COL_DUVIDAS)
                .orderBy("dataHora", Query.Direction.ASCENDING)
                .addSnapshotListener((instantaneo, erro) -> {
                    if (erro != null || instantaneo == null) {
                        Log.e(TAG, "Falha a escutar as dúvidas", erro);
                        return;
                    }
                    List<DocumentSnapshot> alteradas = new ArrayList<>();
                    for (DocumentChange alteracao : instantaneo.getDocumentChanges()) {
                        if (alteracao.getType() != DocumentChange.Type.REMOVED) {
                            alteradas.add(alteracao.getDocument());
                        }
                    }
                    if (!alteradas.isEmpty()) {
                        AppDatabase.EXECUTOR.execute(() -> {
                            for (DocumentSnapshot doc : alteradas) {
                                guardarDuvidaSincrono(doc);
                            }
                        });
                    }
                }));
    }

    private void guardarDuvidaSincrono(DocumentSnapshot doc) {
        try {
            Duvida existente = comunidadeDao.obterDuvidaPorIdRemoto(doc.getId());
            boolean resolvida = Boolean.TRUE.equals(doc.getBoolean("resolvida"));
            if (existente != null) {
                if (existente.isResolvida() != resolvida) {
                    existente.setResolvida(resolvida);
                    comunidadeDao.atualizarDuvida(existente);
                }
                return;
            }
            String uidAutor = doc.getString("autorUid");
            // Igual ao chat: quem foi removido do grupo nao volta a entrar pela
            // porta das duvidas. Sem isto o garantirMembro() abaixo recriava a
            // linha do membro, o ouvinte dos removidos apagava-a outra vez, e as
            // duvidas e respostas ficavam a aparecer e a desaparecer a cada
            // arranque -- levando com elas as respostas que os outros deram.
            if (uidAutor == null || sessao.isUidBloqueadoChat(uidAutor)) {
                return;
            }
            long autorId = repositorio.garantirMembro(uidAutor,
                    doc.getString("autorNome"), lerPapel(doc.getString("autorPapel")));

            Duvida duvida = new Duvida();
            duvida.setAutorId(autorId);
            duvida.setTitulo(doc.getString("titulo"));
            duvida.setDescricao(doc.getString("descricao"));
            duvida.setCategoria(lerCategoria(doc.getString("categoria")));
            duvida.setDataHora(lerData(doc, "dataHora"));
            duvida.setResolvida(resolvida);
            duvida.setIdRemoto(doc.getId());
            duvida.setSincronizado(true);
            comunidadeDao.inserirDuvida(duvida);

            List<DocumentSnapshot> pendentes;
            synchronized (respostasEmEspera) {
                pendentes = respostasEmEspera.remove(doc.getId());
            }
            if (pendentes != null) {
                for (DocumentSnapshot resp : pendentes) {
                    guardarRespostaSincrono(resp);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Falha ao guardar a dúvida recebida", e);
        }
    }

    private void escutarRespostas() {
        escutas.add(colecao(COL_RESPOSTAS)
                .orderBy("dataHora", Query.Direction.ASCENDING)
                .addSnapshotListener((instantaneo, erro) -> {
                    if (erro != null || instantaneo == null) {
                        Log.e(TAG, "Falha a escutar as respostas", erro);
                        return;
                    }
                    List<DocumentSnapshot> novas = new ArrayList<>();
                    for (DocumentChange alteracao : instantaneo.getDocumentChanges()) {
                        if (alteracao.getType() == DocumentChange.Type.ADDED) {
                            novas.add(alteracao.getDocument());
                        }
                    }
                    if (!novas.isEmpty()) {
                        AppDatabase.EXECUTOR.execute(() -> {
                            for (DocumentSnapshot doc : novas) {
                                guardarRespostaSincrono(doc);
                            }
                        });
                    }
                }));
    }

    private void guardarRespostaSincrono(DocumentSnapshot doc) {
        try {
            if (comunidadeDao.obterRespostaPorIdRemoto(doc.getId()) != null) {
                return;
            }
            String uidAutor = doc.getString("autorUid");
            String duvidaRemota = doc.getString("duvidaRemotaId");
            if (uidAutor == null || duvidaRemota == null
                    || sessao.isUidBloqueadoChat(uidAutor)) {
                return;
            }
            Duvida duvida = comunidadeDao.obterDuvidaPorIdRemoto(duvidaRemota);
            if (duvida == null) {
                synchronized (respostasEmEspera) {
                    respostasEmEspera
                            .computeIfAbsent(duvidaRemota, k -> new ArrayList<>())
                            .add(doc);
                }
                return;
            }
            long autorId = repositorio.garantirMembro(uidAutor,
                    doc.getString("autorNome"), lerPapel(doc.getString("autorPapel")));

            Resposta resposta = new Resposta();
            resposta.setDuvidaId(duvida.getId());
            resposta.setAutorId(autorId);
            resposta.setTexto(doc.getString("texto"));
            resposta.setDataHora(lerData(doc, "dataHora"));
            resposta.setIdRemoto(doc.getId());
            resposta.setSincronizado(true);
            comunidadeDao.inserirResposta(resposta);
        } catch (Exception e) {
            Log.e(TAG, "Falha ao guardar a resposta recebida", e);
        }
    }

    private void escutarPerfilFamilia() {
        escutas.add(colecao(COL_PERFIL)
                .document(DOC_INFO_PERFIL)
                .addSnapshotListener((doc, erro) -> {
                    if (erro != null) {
                        Log.w(TAG, "Perfil da família indisponível na nuvem", erro);
                        return;
                    }
                    if (doc == null || !doc.exists()) {
                        return;
                    }
                    aplicarPerfilRemoto(doc);
                }));
    }

    private void aplicarPerfilRemoto(DocumentSnapshot doc) {
        AppDatabase.EXECUTOR.execute(() -> {
            try {
                long atualizadoRemoto = lerData(doc, "atualizadoEm");
                if (atualizadoRemoto <= sessao.getPerfilAtualizadoEm()) {
                    return;
                }
                String idosoNome = doc.getString("idosoNome");
                String idosoDesc = doc.getString("idosoDescricao");
                String cuidadorNome = doc.getString("cuidadorNome");
                String cuidadorDesc = doc.getString("cuidadorDescricao");

                if (idosoNome != null && !idosoNome.trim().isEmpty()) {
                    Membro idoso = membroDao.obterIdoso();
                    if (idoso == null) {
                        idoso = new Membro();
                        idoso.setPapel(PapelMembro.IDOSO);
                        idoso.setPodeVerHistorial(true);
                        idoso.setNome(idosoNome.trim());
                        idoso.setDescricao(idosoDesc);
                        membroDao.inserir(idoso);
                    } else {
                        idoso.setNome(idosoNome.trim());
                        idoso.setDescricao(idosoDesc);
                        membroDao.atualizar(idoso);
                    }
                    sessao.atualizarNomeIdoso(idosoNome.trim());
                    sessao.setDescricaoIdoso(idosoDesc);
                }

                if (cuidadorNome != null && !cuidadorNome.trim().isEmpty()) {
                    Membro cuidador = membroDao.obterCuidador();
                    if (cuidador == null) {
                        cuidador = new Membro();
                        cuidador.setPapel(PapelMembro.CUIDADOR);
                        cuidador.setPodeVerHistorial(true);
                        cuidador.setRecebeAvisos(true);
                        cuidador.setNome(cuidadorNome.trim());
                        cuidador.setDescricao(cuidadorDesc);
                        membroDao.inserir(cuidador);
                    } else {
                        cuidador.setNome(cuidadorNome.trim());
                        cuidador.setDescricao(cuidadorDesc);
                        membroDao.atualizar(cuidador);
                    }
                    sessao.atualizarNomeCuidador(cuidadorNome.trim());
                    sessao.setDescricaoCuidador(cuidadorDesc);
                }

                sessao.setPerfilAtualizadoEm(atualizadoRemoto);
            } catch (Exception e) {
                Log.e(TAG, "Falha ao aplicar perfil remoto da família", e);
            }
        });
    }

    private void escutarRemovidos() {
        escutas.add(colecao(COL_REMOVIDOS)
                .addSnapshotListener((instantaneo, erro) -> {
                    if (erro != null) {
                        Log.w(TAG, "Lista de removidos indisponível na nuvem", erro);
                        return;
                    }
                    if (instantaneo == null) {
                        return;
                    }
                    List<DocumentSnapshot> removidos = new ArrayList<>();
                    for (DocumentChange alteracao : instantaneo.getDocumentChanges()) {
                        if (alteracao.getType() != DocumentChange.Type.REMOVED) {
                            removidos.add(alteracao.getDocument());
                        }
                    }
                    if (!removidos.isEmpty()) {
                        AppDatabase.EXECUTOR.execute(() -> {
                            for (DocumentSnapshot doc : removidos) {
                                aplicarRemocaoRemotaSincrona(doc);
                            }
                        });
                    }
                }));
    }

    private void aplicarRemocaoRemotaSincrona(DocumentSnapshot doc) {
        String uidRemovido = doc.getString("uidRemovido");
        if (uidRemovido == null || uidRemovido.trim().isEmpty()) {
            uidRemovido = doc.getId();
        }
        try {
            if (uidRemovido.equals(sessao.getUidRemoto())) {
                parar();
                sessao.setCodigoFamilia(null);
                return;
            }
            // Bloquear basta: a linha do membro FICA na base de dados.
            // Apagá-la levava atrás, por CASCADE, as mensagens, as notas e as
            // dúvidas da pessoa — e as respostas que os outros lhe deram, que
            // não são dela. Quem está bloqueado deixa de ser mostrado no
            // observarRedeDeApoioAtiva() do repositório.
            sessao.bloquearUidChat(uidRemovido);
        } catch (Exception e) {
            Log.e(TAG, "Falha ao aplicar remoção remota", e);
        }
    }

    /** Publica os nomes e breves descrições do Idoso e do Cuidador para a família. */
    public void publicarPerfilFamilia() {
        if (!ativa || codigoSeguro() == null) {
            return;
        }
        AppDatabase.EXECUTOR.execute(() -> {
            if (!ativa || codigoSeguro() == null) {
                return;
            }
            try {
                String uid = sessao.getUidRemoto();
                if (uid == null) {
                    return;
                }
                Membro idoso = membroDao.obterIdoso();
                Membro cuidador = membroDao.obterCuidador();
                String idosoNome = idoso != null && idoso.getNome() != null
                        ? idoso.getNome() : sessao.getNomeIdoso();
                String idosoDesc = idoso != null && idoso.getDescricao() != null
                        ? idoso.getDescricao() : sessao.getDescricaoIdoso();
                String cuidadorNome = cuidador != null && cuidador.getNome() != null
                        ? cuidador.getNome() : sessao.getNomeCuidador();
                String cuidadorDesc = cuidador != null && cuidador.getDescricao() != null
                        ? cuidador.getDescricao() : sessao.getDescricaoCuidador();

                long agora = Math.max(System.currentTimeMillis(), sessao.getPerfilAtualizadoEm());
                sessao.setPerfilAtualizadoEm(agora);

                Map<String, Object> dados = new HashMap<>();
                dados.put("autorUid", uid);
                dados.put("idosoNome", idosoNome == null ? "" : idosoNome);
                dados.put("idosoDescricao", idosoDesc == null ? "" : idosoDesc);
                dados.put("cuidadorNome", cuidadorNome == null ? "" : cuidadorNome);
                dados.put("cuidadorDescricao", cuidadorDesc == null ? "" : cuidadorDesc);
                dados.put("atualizadoEm", agora);

                colecao(COL_PERFIL).document(DOC_INFO_PERFIL).set(dados)
                        .addOnFailureListener(e ->
                                Log.w(TAG, "Falha ao publicar perfil da família na nuvem", e));
            } catch (Exception e) {
                Log.e(TAG, "Erro ao preparar perfil da família", e);
            }
        });
    }

    /** Publica a remoção de um participante do grupo do chat para os outros telemóveis. */
    public void publicarRemocaoMembro(String uidRemovido, String nomeRemovido) {
        if (!ativa || codigoSeguro() == null || uidRemovido == null || uidRemovido.trim().isEmpty()) {
            return;
        }
        String meuUid = sessao.getUidRemoto();
        if (meuUid == null) {
            return;
        }
        Map<String, Object> dados = new HashMap<>();
        dados.put("uidRemovido", uidRemovido.trim());
        dados.put("nomeRemovido", nomeRemovido == null ? "" : nomeRemovido.trim());
        dados.put("removidoPorUid", meuUid);
        dados.put("removidoEm", System.currentTimeMillis());

        colecao(COL_REMOVIDOS).document(uidRemovido.trim()).set(dados)
                .addOnFailureListener(e ->
                        Log.w(TAG, "Falha ao publicar remoção do grupo na nuvem", e));
    }

    // ==================================================================
    //  Carregar: o que foi escrito neste telemóvel
    // ==================================================================

    /** Envia para a nuvem tudo o que ficou por sincronizar, por exemplo por falta de rede. */
    public void enviarPendentes() {
        if (!ativa) {
            return;
        }
        AppDatabase.EXECUTOR.execute(() -> {
            if (!ativa || codigoSeguro() == null) {
                return;
            }
            try {
                for (MensagemChat mensagem : chatDao.listarPorSincronizar()) {
                    enviarMensagem(mensagem);
                }
                for (Duvida duvida : comunidadeDao.listarDuvidasPorSincronizar()) {
                    enviarDuvida(duvida);
                }
                for (Resposta resposta : comunidadeDao.listarRespostasPorSincronizar()) {
                    enviarResposta(resposta);
                }
            } catch (Exception e) {
                Log.e(TAG, "Falha ao enviar o que estava pendente", e);
            }
        });
    }

    private void enviarMensagem(MensagemChat mensagem) {
        String docId = mensagem.getIdRemoto();
        if (docId == null) {
            return; // sem identificador global não há envio seguro
        }
        Map<String, Object> dados = baseDoAutor(mensagem.getAutorId());
        dados.put("texto", mensagem.getTexto());
        dados.put("dataHora", mensagem.getDataHora());
        dados.put("tipo", mensagem.getTipo() == null ? "TEXTO" : mensagem.getTipo().name());

        // document(id).set() em vez de add(): o identificador é nosso, por isso
        // reenviar a mesma mensagem escreve por cima em vez de criar outra.
        colecao(COL_MENSAGENS).document(docId).set(dados)
                .addOnSuccessListener(ignorado -> comExecutor("marcar a mensagem como enviada",
                        () -> chatDao.marcarSincronizada(mensagem.getId(), docId)))
                .addOnFailureListener(e ->
                        Log.e(TAG, "Falha ao enviar a mensagem " + mensagem.getId(), e));
    }

    private void enviarDuvida(Duvida duvida) {
        String docId = duvida.getIdRemoto();
        if (docId == null) {
            return;
        }
        Map<String, Object> dados = baseDoAutor(duvida.getAutorId());
        dados.put("titulo", duvida.getTitulo());
        dados.put("descricao", duvida.getDescricao());
        dados.put("categoria", duvida.getCategoria() == null
                ? CategoriaDuvida.OUTRO.name() : duvida.getCategoria().name());
        dados.put("dataHora", duvida.getDataHora());
        dados.put("resolvida", duvida.isResolvida());

        colecao(COL_DUVIDAS).document(docId).set(dados)
                .addOnSuccessListener(ignorado -> comExecutor("marcar a dúvida como enviada",
                        () -> comunidadeDao.marcarDuvidaSincronizada(duvida.getId(), docId)))
                .addOnFailureListener(e ->
                        Log.e(TAG, "Falha ao enviar a dúvida " + duvida.getId(), e));
    }

    private void enviarResposta(Resposta resposta) {
        String docId = resposta.getIdRemoto();
        if (docId == null) {
            return;
        }
        // Uma resposta só pode subir depois de a dúvida a que pertence ter identificador.
        String duvidaRemota = idRemotoDaDuvida(resposta.getDuvidaId());
        if (duvidaRemota == null) {
            return; // a dúvida ainda não subiu; tenta-se outra vez no próximo arranque
        }
        Map<String, Object> dados = baseDoAutor(resposta.getAutorId());
        dados.put("duvidaRemotaId", duvidaRemota);
        dados.put("texto", resposta.getTexto());
        dados.put("dataHora", resposta.getDataHora());

        colecao(COL_RESPOSTAS).document(docId).set(dados)
                .addOnSuccessListener(ignorado -> comExecutor("marcar a resposta como enviada",
                        () -> comunidadeDao.marcarRespostaSincronizada(resposta.getId(), docId)))
                .addOnFailureListener(e ->
                        Log.e(TAG, "Falha ao enviar a resposta " + resposta.getId(), e));
    }

    // ==================================================================
    //  Auxiliares
    // ==================================================================

    /** Campos de autor comuns a tudo o que sobe: quem escreveu, como se chama e que papel tem. */
    private Map<String, Object> baseDoAutor(long autorId) {
        Map<String, Object> dados = new HashMap<>();
        Membro autor = membroDao.obterPorId(autorId);
        String uid = autor != null && autor.getUidRemoto() != null
                ? autor.getUidRemoto() : sessao.getUidRemoto();
        dados.put("autorUid", uid);
        dados.put("autorNome", autor != null ? autor.getNome() : sessao.getNome());
        dados.put("autorPapel", autor != null && autor.getPapel() != null
                ? autor.getPapel().name() : PapelMembro.CUIDADOR.name());
        return dados;
    }

    private String idRemotoDaDuvida(long duvidaIdLocal) {
        Duvida duvida = comunidadeDao.obterDuvidaPorId(duvidaIdLocal);
        return duvida == null ? null : duvida.getIdRemoto();
    }

    /**
     * Corre uma escrita no executor sem deixar a app fechar se falhar.
     * Os callbacks do Firestore chegam na thread principal; sem isto, uma exceção
     * dentro do executor derrubava a aplicação inteira.
     */
    private static void comExecutor(String operacao, Runnable tarefa) {
        AppDatabase.EXECUTOR.execute(() -> {
            try {
                tarefa.run();
            } catch (Exception e) {
                Log.e(TAG, "Falha ao " + operacao, e);
            }
        });
    }

    private static long lerData(@NonNull DocumentSnapshot doc, String campo) {
        Long valor = doc.getLong(campo);
        return valor == null ? System.currentTimeMillis() : valor;
    }

    private static PapelMembro lerPapel(String valor) {
        if (valor == null) {
            return PapelMembro.CUIDADOR;
        }
        if ("MEDICO".equals(valor)) {
            return PapelMembro.TERAPEUTA;
        }
        try {
            return PapelMembro.valueOf(valor);
        } catch (IllegalArgumentException e) {
            return PapelMembro.OUTRO;
        }
    }

    private static CategoriaDuvida lerCategoria(String valor) {
        if (valor == null) {
            return CategoriaDuvida.OUTRO;
        }
        try {
            return CategoriaDuvida.valueOf(valor);
        } catch (IllegalArgumentException e) {
            return CategoriaDuvida.OUTRO;
        }
    }
}
