package pt.ubi.di.pdm.vital.alarmes;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import pt.ubi.di.pdm.vital.ConsultasActivity;
import pt.ubi.di.pdm.vital.R;
import pt.ubi.di.pdm.vital.data.model.Consulta;
import pt.ubi.di.pdm.vital.util.DataUtil;

/**
 * Notificação "Consulta de Cardiologia · 3 dez às 10:30".
 *
 * Canal próprio, separado da medicação: é um aviso, não um alarme, e a pessoa
 * pode querer silenciar um sem silenciar o outro.
 */
public final class NotificacoesConsulta {

    public static final String CANAL = "lembretes_consultas";

    /** Etiqueta das notificações: os ids das consultas não chocam com os das tomas. */
    private static final String ETIQUETA = "consulta";

    private NotificacoesConsulta() {
    }

    public static void criarCanal(Context contexto) {
        NotificationChannel canal = new NotificationChannel(CANAL,
                "Lembretes de consultas", NotificationManager.IMPORTANCE_HIGH);
        canal.setDescription("Avisa antes de cada consulta marcada");
        NotificationManager gestor = contexto.getSystemService(NotificationManager.class);
        if (gestor != null) {
            gestor.createNotificationChannel(canal);
        }
    }

    public static void mostrar(Context contexto, Consulta consulta) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        String quando = DataUtil.formatarDataCurta(consulta.getDataHora())
                + " às " + DataUtil.formatarHora(consulta.getDataHora());
        String titulo = "Consulta de " + consulta.getEspecialidade();

        StringBuilder detalhe = new StringBuilder(quando);
        if (consulta.getLocal() != null && !consulta.getLocal().trim().isEmpty()) {
            detalhe.append(" · ").append(consulta.getLocal());
        }
        if (consulta.getMedico() != null && !consulta.getMedico().trim().isEmpty()) {
            detalhe.append("\n").append(consulta.getMedico());
        }

        PendingIntent abrir = PendingIntent.getActivity(contexto, (int) consulta.getId(),
                new Intent(contexto, ConsultasActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder construtor = new NotificationCompat.Builder(contexto, CANAL)
                .setSmallIcon(R.drawable.ic_calendar)
                .setContentTitle(titulo)
                .setContentText(quando)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(detalhe.toString()))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(abrir);

        try {
            NotificationManagerCompat.from(contexto)
                    .notify(ETIQUETA, (int) consulta.getId(), construtor.build());
        } catch (SecurityException e) {
            // Permissão retirada entretanto.
        }
    }
}
