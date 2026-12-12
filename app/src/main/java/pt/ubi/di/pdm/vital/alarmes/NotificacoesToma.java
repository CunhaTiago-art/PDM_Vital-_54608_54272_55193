package pt.ubi.di.pdm.vital.alarmes;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import pt.ubi.di.pdm.vital.AlertaAlarmeActivity;
import pt.ubi.di.pdm.vital.EmergenciaActivity;
import pt.ubi.di.pdm.vital.R;
import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.model.TomaDeHoje;
import pt.ubi.di.pdm.vital.util.DataUtil;

/**
 * Notificações de "Hora da medicação".
 *
 * Cada toma tem a sua notificação (o id é o id do registo), com três botões —
 * "JÁ TOMEI", "ADIAR" e "SOS" — e, com o ecrã bloqueado, abre logo o ecrã de alarme
 * em ecrã inteiro, como um despertador.
 */
public final class NotificacoesToma {

    public static final String CANAL = "lembretes_tomas";

    /** Código de pedido do botão SOS; negativo para não chocar com ids de tomas. */
    private static final int PEDIDO_SOS = -1;

    private NotificacoesToma() {
    }

    /** Cria o canal; pode ser chamado as vezes que for preciso. */
    public static void criarCanal(Context contexto) {
        NotificationChannel canal = new NotificationChannel(CANAL,
                "Lembretes de medicação", NotificationManager.IMPORTANCE_HIGH);
        canal.setDescription("Avisa à hora de cada toma");
        canal.enableVibration(true);
        canal.setVibrationPattern(new long[]{0, 800, 400, 800, 400, 800});
        canal.setLockscreenVisibility(NotificationCompat.VISIBILITY_PUBLIC);

        Uri som = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (som == null) {
            som = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        canal.setSound(som, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build());

        NotificationManager gestor = contexto.getSystemService(NotificationManager.class);
        if (gestor != null) {
            gestor.createNotificationChannel(canal);
        }
    }

    public static void mostrar(Context contexto, TomaDeHoje toma) {
        SessionManager sessao = new SessionManager(contexto);
        if (!notificacoesEfetivamenteAtivas(sessao.isNotificacoesAtivas(),
                temPermissaoNotificacoes(contexto))) {
            return; // desativadas na app ou sem permissão do sistema; a toma continua no dashboard
        }

        long id = toma.registo.getId();
        String hora = DataUtil.formatarHora(toma.registo.getDataPrevista());

        PendingIntent abrirAlarme = PendingIntent.getActivity(contexto, (int) id,
                new Intent(contexto, AlertaAlarmeActivity.class)
                        .putExtra(AlertaAlarmeActivity.EXTRA_REGISTO_ID, id)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder construtor = new NotificationCompat.Builder(contexto, CANAL)
                .setSmallIcon(R.drawable.ic_medication)
                .setContentTitle("Hora da medicação · " + hora)
                .setContentText(toma.getNomeCompleto())
                .setStyle(new NotificationCompat.BigTextStyle()
                        .bigText(toma.getNomeCompleto() + "\n" + toma.getDescricao()))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setWhen(toma.registo.getDataPrevista())
                .setShowWhen(true)
                .setAutoCancel(true)
                .setContentIntent(abrirAlarme)
                .addAction(0, "JÁ TOMEI", acao(contexto, AcaoTomaReceiver.ACAO_TOMEI, id))
                // Rótulo curto: com três botões, "ADIAR 10 MIN" aparecia cortado.
                .addAction(0, "ADIAR", acao(contexto, AcaoTomaReceiver.ACAO_ADIAR, id))
                // Se a pessoa se sentir mal à hora do remédio, a ajuda fica a um toque.
                .addAction(0, "SOS", PendingIntent.getActivity(contexto, PEDIDO_SOS,
                        new Intent(contexto, EmergenciaActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        if (ecraInteiroEfetivamenteAtivo(sessao.isAlarmeEcraInteiroAtivo(),
                podeUsarEcraInteiro(contexto))) {
            construtor.setFullScreenIntent(abrirAlarme, true);
        }

        try {
            NotificationManagerCompat.from(contexto).notify((int) id, construtor.build());
        } catch (SecurityException e) {
            // A permissão pode ter sido retirada entre a verificação e o aviso.
        }
    }

    public static void cancelar(Context contexto, long registoId) {
        NotificationManagerCompat.from(contexto).cancel((int) registoId);
    }

    /** Verifica se o sistema permite mostrar notificações desta app. */
    public static boolean temPermissaoNotificacoes(Context contexto) {
        if (!NotificationManagerCompat.from(contexto).areNotificationsEnabled()) {
            return false;
        }
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Verdadeiro só quando as notificações estão ativas na app e autorizadas pelo Android. */
    public static boolean notificacoesEfetivamenteAtivas(boolean preferenciaApp, boolean permissaoSistema) {
        return preferenciaApp && permissaoSistema;
    }

    /** Verdadeiro só quando o alarme em ecrã inteiro está ativo na app e autorizado pelo Android. */
    public static boolean ecraInteiroEfetivamenteAtivo(boolean preferenciaApp, boolean permissaoSistema) {
        return preferenciaApp && permissaoSistema;
    }

    /** No Android 14+, abrir o alarme sobre o ecrã bloqueado exige autorização explícita. */
    public static boolean podeUsarEcraInteiro(Context contexto) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return true;
        }
        NotificationManager gestor = contexto.getSystemService(NotificationManager.class);
        return gestor != null && gestor.canUseFullScreenIntent();
    }

    /**
     * Ação diferente em cada botão: o sistema distingue os PendingIntent pela ação
     * e pelo código de pedido, por isso o "Já tomei" de uma toma nunca apaga o de outra.
     */
    private static PendingIntent acao(Context contexto, String acao, long registoId) {
        Intent intent = new Intent(contexto, AcaoTomaReceiver.class)
                .setAction(acao)
                .putExtra(AlertaAlarmeActivity.EXTRA_REGISTO_ID, registoId);
        return PendingIntent.getBroadcast(contexto, (int) registoId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
