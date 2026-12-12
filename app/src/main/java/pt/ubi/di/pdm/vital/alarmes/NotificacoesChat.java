package pt.ubi.di.pdm.vital.alarmes;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.TaskStackBuilder;

import java.util.List;

import pt.ubi.di.pdm.vital.ChatFamiliaActivity;
import pt.ubi.di.pdm.vital.MainActivity;
import pt.ubi.di.pdm.vital.R;
import pt.ubi.di.pdm.vital.data.SessionManager;

/**
 * Notificações do Chat da família.
 *
 * Canal próprio, separado dos alarmes da medicação e dos lembretes de consultas.
 * Respeita tanto a permissão do Android como a preferência local em Definições.
 */
public final class NotificacoesChat {

    public static final String CANAL = "mensagens_chat";
    private static final String ETIQUETA = "chat_familia";
    private static final int NOTIFICACAO_ID = 4001;
    private static final int PEDIDO_ABRIR = 4001;
    private static final int MAX_LINHAS_RESUMO = 5;

    private static volatile boolean chatAberto;

    /** Resumo mínimo de uma mensagem recebida, para mostrar numa notificação agrupada. */
    public static final class NovaMensagem {
        public final String autor;
        public final String texto;

        public NovaMensagem(String autor, String texto) {
            this.autor = autor;
            this.texto = texto;
        }
    }

    private NotificacoesChat() {
    }

    public static void setChatAberto(boolean aberto) {
        chatAberto = aberto;
    }

    public static void criarCanal(Context contexto) {
        NotificationChannel canal = new NotificationChannel(CANAL,
                "Mensagens do chat", NotificationManager.IMPORTANCE_HIGH);
        canal.setDescription("Avisa quando chega uma nova mensagem no chat da família");
        canal.enableVibration(true);
        NotificationManager gestor = contexto.getSystemService(NotificationManager.class);
        if (gestor != null) {
            gestor.createNotificationChannel(canal);
        }
    }

    public static void mostrar(Context contexto, String autorNome, String texto) {
        if (!podeNotificar(contexto)) {
            return;
        }

        String autor = normalizarAutor(autorNome);
        String corpo = normalizarTexto(texto);

        NotificationCompat.Builder construtor = new NotificationCompat.Builder(contexto, CANAL)
                .setSmallIcon(R.drawable.ic_chat)
                .setContentTitle("Nova mensagem · " + autor)
                .setContentText(corpo)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(corpo))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(criarIntentAbrirChat(contexto));

        enviar(contexto, construtor);
    }

    /**
     * Mostra uma única notificação para um lote de novas mensagens recebidas (ex.: após
     * sincronização em segundo plano), evitando vários avisos seguidos no mesmo segundo.
     */
    public static void mostrarNovas(Context contexto, List<NovaMensagem> novas) {
        if (novas == null || novas.isEmpty()) {
            return;
        }
        if (novas.size() == 1) {
            NovaMensagem unica = novas.get(0);
            mostrar(contexto, unica.autor, unica.texto);
            return;
        }
        if (!podeNotificar(contexto)) {
            return;
        }

        NovaMensagem ultima = novas.get(novas.size() - 1);
        String titulo = novas.size() + " novas mensagens no chat";
        String resumo = normalizarAutor(ultima.autor) + ": " + normalizarTexto(ultima.texto);

        NotificationCompat.InboxStyle estilo = new NotificationCompat.InboxStyle()
                .setBigContentTitle(titulo);
        int inicio = Math.max(0, novas.size() - MAX_LINHAS_RESUMO);
        for (int i = inicio; i < novas.size(); i++) {
            NovaMensagem item = novas.get(i);
            estilo.addLine(normalizarAutor(item.autor) + ": " + normalizarTexto(item.texto));
        }

        NotificationCompat.Builder construtor = new NotificationCompat.Builder(contexto, CANAL)
                .setSmallIcon(R.drawable.ic_chat)
                .setContentTitle(titulo)
                .setContentText(resumo)
                .setStyle(estilo)
                .setNumber(novas.size())
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(criarIntentAbrirChat(contexto));

        enviar(contexto, construtor);
    }

    public static void cancelar(Context contexto) {
        NotificationManagerCompat.from(contexto).cancel(ETIQUETA, NOTIFICACAO_ID);
    }

    private static boolean podeNotificar(Context contexto) {
        if (chatAberto) {
            return false;
        }
        SessionManager sessao = new SessionManager(contexto);
        return NotificacoesToma.notificacoesEfetivamenteAtivas(sessao.isNotificacoesAtivas(),
                NotificacoesToma.temPermissaoNotificacoes(contexto));
    }

    private static PendingIntent criarIntentAbrirChat(Context contexto) {
        TaskStackBuilder pilha = TaskStackBuilder.create(contexto);
        pilha.addNextIntent(new Intent(contexto, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        pilha.addNextIntent(new Intent(contexto, ChatFamiliaActivity.class));
        PendingIntent pi = pilha.getPendingIntent(
                PEDIDO_ABRIR,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (pi != null) {
            return pi;
        }
        return PendingIntent.getActivity(contexto, PEDIDO_ABRIR,
                new Intent(contexto, ChatFamiliaActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void enviar(Context contexto, NotificationCompat.Builder construtor) {
        try {
            NotificationManagerCompat.from(contexto)
                    .notify(ETIQUETA, NOTIFICACAO_ID, construtor.build());
        } catch (SecurityException e) {
            // Permissão retirada entretanto.
        }
    }

    private static String normalizarAutor(String autorNome) {
        return (autorNome == null || autorNome.trim().isEmpty())
                ? "Chat da família" : autorNome.trim();
    }

    private static String normalizarTexto(String texto) {
        return (texto == null || texto.trim().isEmpty())
                ? "Enviou uma nova mensagem." : texto.trim();
    }
}
