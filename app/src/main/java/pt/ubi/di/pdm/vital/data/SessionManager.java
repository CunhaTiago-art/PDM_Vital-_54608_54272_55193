package pt.ubi.di.pdm.vital.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import pt.ubi.di.pdm.vital.data.model.PapelMembro;

/**
 * Guarda quem está a usar a app neste telemóvel e a que família pertence.
 *
 * São três coisas distintas:
 *  - o perfil escolhido no ecrã de Entrada (Idoso ou Cuidador);
 *  - o membro correspondente na base de dados local, que dá acesso às permissões;
 *  - o uid da autenticação anónima do Firebase, que identifica este telemóvel
 *    perante os outros telemóveis da mesma família.
 *
 * Isto vive em SharedPreferences e não em Room porque é configuração da aplicação,
 * não são dados do utente.
 */
public class SessionManager {

    private static final String FICHEIRO = "VitalPlusPrefs";

    // Chaves já escritas pelo ecrã de Entrada
    private static final String NOME = "utilizador_nome";
    private static final String PERFIL = "utilizador_perfil";

    // Chaves acrescentadas pela camada de dados
    private static final String MEMBRO_ID = "membro_id";
    private static final String UID_REMOTO = "uid_remoto";
    private static final String CODIGO_FAMILIA = "codigo_familia";
    private static final String NOME_FAMILIA = "nome_familia";

    // Preferências locais de alertas neste telemóvel (mantidas ao trocar de perfil)
    private static final String NOTIFICACOES_ATIVAS = "notificacoes_ativas";
    private static final String ALARME_ECRA_INTEIRO_ATIVO = "alarme_ecra_inteiro_ativo";

    // Identidade partilhada dos perfis (Idoso e Cuidador) e controlo do grupo de chat
    private static final String NOME_IDOSO = "nome_idoso";
    private static final String DESCRICAO_IDOSO = "descricao_idoso";
    private static final String NOME_CUIDADOR = "nome_cuidador";
    private static final String DESCRICAO_CUIDADOR = "descricao_cuidador";
    private static final String PERFIL_ATUALIZADO_EM = "perfil_atualizado_em";
    private static final String UIDS_BLOQUEADOS_CHAT = "uids_bloqueados_chat";
    private static final String ULTIMA_MSG_NOTIFICADA_IDOSO = "ultima_msg_notificada_idoso";
    private static final String ULTIMA_MSG_NOTIFICADA_CUIDADOR = "ultima_msg_notificada_cuidador";
    private static final String ULTIMA_DATA_CHAT_REMOTO = "ultima_data_chat_remoto";

    /** Caracteres do código de família: sem I, O, 0 e 1, que se confundem a ler. */
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(FICHEIRO, Context.MODE_PRIVATE);
    }

    // ---------- Perfil escolhido na Entrada ----------

    public String getNome() {
        return prefs.getString(NOME, null);
    }

    public String getPerfil() {
        return prefs.getString(PERFIL, "Idoso");
    }

    public boolean isIdoso() {
        return "Idoso".equalsIgnoreCase(getPerfil());
    }

    /** Converte o perfil do ecrã de Entrada no papel usado na base de dados. */
    public PapelMembro getPapel() {
        return isIdoso() ? PapelMembro.IDOSO : PapelMembro.CUIDADOR;
    }

    public void guardarPerfil(String nome, String perfil) {
        SharedPreferences.Editor editor = prefs.edit()
                .putString(NOME, nome)
                .putString(PERFIL, perfil);
        if (nome != null && !nome.trim().isEmpty()) {
            if ("Idoso".equalsIgnoreCase(perfil)) {
                editor.putString(NOME_IDOSO, nome.trim());
            } else {
                editor.putString(NOME_CUIDADOR, nome.trim());
            }
        }
        editor.apply();
    }

    // ---------- Nomes e descrições do Idoso e do Cuidador ----------

    public String getNomeIdoso() {
        return prefs.getString(NOME_IDOSO, null);
    }

    public void atualizarNomeIdoso(String nome) {
        String limpo = nome == null ? null : nome.trim();
        SharedPreferences.Editor editor = prefs.edit().putString(NOME_IDOSO, limpo);
        if (isIdoso() && limpo != null && !limpo.isEmpty()) {
            editor.putString(NOME, limpo);
        }
        editor.apply();
    }

    public String getDescricaoIdoso() {
        return prefs.getString(DESCRICAO_IDOSO, null);
    }

    public void setDescricaoIdoso(String descricao) {
        String limpo = descricao == null ? null : descricao.trim();
        prefs.edit().putString(DESCRICAO_IDOSO, limpo == null || limpo.isEmpty() ? null : limpo).apply();
    }

    public String getNomeCuidador() {
        return prefs.getString(NOME_CUIDADOR, null);
    }

    public void atualizarNomeCuidador(String nome) {
        String limpo = nome == null ? null : nome.trim();
        SharedPreferences.Editor editor = prefs.edit().putString(NOME_CUIDADOR, limpo);
        if (!isIdoso() && limpo != null && !limpo.isEmpty()) {
            editor.putString(NOME, limpo);
        }
        editor.apply();
    }

    public String getDescricaoCuidador() {
        return prefs.getString(DESCRICAO_CUIDADOR, null);
    }

    public void setDescricaoCuidador(String descricao) {
        String limpo = descricao == null ? null : descricao.trim();
        prefs.edit().putString(DESCRICAO_CUIDADOR, limpo == null || limpo.isEmpty() ? null : limpo).apply();
    }

    public long getPerfilAtualizadoEm() {
        return prefs.getLong(PERFIL_ATUALIZADO_EM, 0L);
    }

    public void setPerfilAtualizadoEm(long timestamp) {
        prefs.edit().putLong(PERFIL_ATUALIZADO_EM, timestamp).apply();
    }

    // ---------- Pessoas removidas do grupo de chat ----------

    public Set<String> getUidsBloqueadosChat() {
        Set<String> guardados = prefs.getStringSet(UIDS_BLOQUEADOS_CHAT, null);
        return guardados == null ? Collections.emptySet() : new HashSet<>(guardados);
    }

    public void bloquearUidChat(String uid) {
        if (uid == null || uid.trim().isEmpty()) {
            return;
        }
        Set<String> atual = new HashSet<>(getUidsBloqueadosChat());
        atual.add(uid.trim());
        prefs.edit().putStringSet(UIDS_BLOQUEADOS_CHAT, atual).apply();
    }

    public boolean isUidBloqueadoChat(String uid) {
        return uid != null && getUidsBloqueadosChat().contains(uid.trim());
    }

    // ---------- Controlo da última mensagem de chat notificada ----------

    public long getUltimaMensagemNotificada() {
        String chave = isIdoso() ? ULTIMA_MSG_NOTIFICADA_IDOSO : ULTIMA_MSG_NOTIFICADA_CUIDADOR;
        return prefs.getLong(chave, 0L);
    }

    public void setUltimaMensagemNotificada(long mensagemId) {
        String chave = isIdoso() ? ULTIMA_MSG_NOTIFICADA_IDOSO : ULTIMA_MSG_NOTIFICADA_CUIDADOR;
        prefs.edit().putLong(chave, mensagemId).apply();
    }

    /** Timestamp mais recente já recebido do Firestore para o chat da família atual. */
    public long getUltimaDataChatRemoto() {
        return prefs.getLong(ULTIMA_DATA_CHAT_REMOTO, 0L);
    }

    public void atualizarUltimaDataChatRemoto(long dataHora) {
        if (dataHora > getUltimaDataChatRemoto()) {
            prefs.edit().putLong(ULTIMA_DATA_CHAT_REMOTO, dataHora).apply();
        }
    }

    // ---------- Membro correspondente na base de dados ----------

    /** Id do membro que representa quem está a usar o telemóvel; 0 se ainda não houver. */
    public long getMembroId() {
        return prefs.getLong(MEMBRO_ID, 0L);
    }

    public void setMembroId(long id) {
        prefs.edit().putLong(MEMBRO_ID, id).apply();
    }

    // ---------- Identidade na nuvem ----------

    /** Uid da autenticação anónima do Firebase; null enquanto não houver ligação. */
    public String getUidRemoto() {
        return prefs.getString(UID_REMOTO, null);
    }

    public void setUidRemoto(String uid) {
        prefs.edit().putString(UID_REMOTO, uid).apply();
    }

    // ---------- Família (nome de apresentação e código partilhado) ----------

    /**
     * Nome dado à família, ou null enquanto não houver nenhum.
     *
     * É apenas uma etiqueta para o ecrã. O código continua a ser a chave da
     * família no Firestore (familias/{codigo}) e nunca muda por causa disto:
     * mudar o código mudaria o endereço na nuvem e deixaria a conversa antiga
     * para trás, além de tornar o único segredo que existe mais fácil de adivinhar.
     */
    public String getNomeFamilia() {
        return prefs.getString(NOME_FAMILIA, null);
    }

    public void setNomeFamilia(String nome) {
        prefs.edit().putString(NOME_FAMILIA,
                nome == null || nome.trim().isEmpty() ? null : nome.trim()).apply();
    }

    /** O que se mostra no ecrã: o nome, se existir, senão o próprio código. */
    public String getEtiquetaFamilia() {
        String nome = getNomeFamilia();
        return nome == null || nome.trim().isEmpty() ? getCodigoFamilia() : nome.trim();
    }

    /**
     * Código partilhado que junta os telemóveis da mesma família na mesma conversa.
     * Null enquanto ninguém tiver criado nem introduzido um.
     */
    public String getCodigoFamilia() {
        return prefs.getString(CODIGO_FAMILIA, null);
    }

    public void setCodigoFamilia(String codigo) {
        String normalizado = codigo == null ? null : codigo.trim().toUpperCase(Locale.ROOT);
        String anterior = getCodigoFamilia();
        SharedPreferences.Editor editor = prefs.edit().putString(CODIGO_FAMILIA, normalizado);
        boolean mudou = (anterior == null && normalizado != null)
                || (anterior != null && !anterior.equals(normalizado));
        if (mudou) {
            editor.remove(ULTIMA_DATA_CHAT_REMOTO)
                    .remove(ULTIMA_MSG_NOTIFICADA_IDOSO)
                    .remove(ULTIMA_MSG_NOTIFICADA_CUIDADOR);
        }
        editor.apply();
    }

    public boolean temFamilia() {
        String codigo = getCodigoFamilia();
        return codigo != null && !codigo.isEmpty();
    }

    /** Gera um código novo de seis caracteres, para quem cria a família. */
    public static String gerarCodigoFamilia() {
        SecureRandom aleatorio = new SecureRandom();
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    // ---------- Preferências de alertas ----------

    public boolean isNotificacoesAtivas() {
        return prefs.getBoolean(NOTIFICACOES_ATIVAS, true);
    }

    public void setNotificacoesAtivas(boolean ativas) {
        prefs.edit().putBoolean(NOTIFICACOES_ATIVAS, ativas).apply();
    }

    public boolean isAlarmeEcraInteiroAtivo() {
        return prefs.getBoolean(ALARME_ECRA_INTEIRO_ATIVO, true);
    }

    public void setAlarmeEcraInteiroAtivo(boolean ativo) {
        prefs.edit().putBoolean(ALARME_ECRA_INTEIRO_ATIVO, ativo).apply();
    }

    /** Apaga a sessão sem tocar nos dados clínicos guardados no Room. */
    public void terminarSessao() {
        prefs.edit()
                .remove(MEMBRO_ID)
                .remove(UID_REMOTO)
                .remove(NOME)
                .remove(PERFIL)
                .apply();
    }
}
