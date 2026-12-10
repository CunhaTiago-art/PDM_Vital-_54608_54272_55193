package pt.ubi.di.pdm.vital.alarmes;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import pt.ubi.di.pdm.vital.ChatFamiliaActivity;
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

    private static volatile boolean chatAberto;

    private NotificacoesChat() {
    }

    public static void setChatAberto(boolean aberto) {
        chatAberto = aberto;
    }

    public static boolean isChatAberto() {
        return chatAberto;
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
        if (chatAberto) {
            return;
        }
        SessionManager sessao = new SessionManager(contexto);
        if (!NotificacoesToma.notificacoesEfetivamenteAtivas(sessao.isNotificacoesAtivas(),
                NotificacoesToma.temPermissaoNotificacoes(contexto))) {
            return;
        }

        String autor = (autorNome == null || autorNome.trim().isEmpty())
                ? "Chat da família" : autorNome.trim();
        String corpo = (texto == null || texto.trim().isEmpty())
                ? "Enviou uma nova mensagem." : texto.trim();

        PendingIntent abrir = PendingIntent.getActivity(contexto, PEDIDO_ABRIR,
                new Intent(contexto, ChatFamiliaActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder construtor = new NotificationCompat.Builder(contexto, CANAL)
                .setSmallIcon(R.drawable.ic_chat)
                .setContentTitle("Nova mensagem · " + autor)
                .setContentText(corpo)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(corpo))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(abrir);

        try {
            NotificationManagerCompat.from(contexto)
                    .notify(ETIQUETA, NOTIFICACAO_ID, construtor.build());
        } catch (SecurityException e) {
            // Permissão retirada entretanto.
        }
    }

    public static void cancelar(Context contexto) {
        NotificationManagerCompat.from(contexto).cancel(ETIQUETA, NOTIFICACAO_ID);
    }
}
