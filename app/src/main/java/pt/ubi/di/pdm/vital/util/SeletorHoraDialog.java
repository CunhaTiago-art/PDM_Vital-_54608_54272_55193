package pt.ubi.di.pdm.vital.util;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import java.util.Locale;

import pt.ubi.di.pdm.vital.R;

/**
 * Seletor de hora em roda com loop infinito (00-23 e 00-59),
 * mais fácil de usar por seniores do que o relógio circular de ponteiros.
 */
public final class SeletorHoraDialog {

    public interface AoEscolher {
        void onHoraEscolhida(int hora, int minuto);
    }

    private SeletorHoraDialog() {}

    public static void mostrar(Context context, String titulo, int horaInicial,
                               int minutoInicial, String textoConfirmar, AoEscolher callback) {
        float densidade = context.getResources().getDisplayMetrics().density;

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER);
        int pad = (int) (20 * densidade);
        container.setPadding(pad, pad, pad, pad);

        NumberPicker npHora = new NumberPicker(context);
        npHora.setMinValue(0);
        npHora.setMaxValue(23);
        npHora.setValue(Math.max(0, Math.min(23, horaInicial)));
        npHora.setWrapSelectorWheel(true); // Loop infinito: 23 -> 00
        npHora.setFormatter(i -> String.format(Locale.ROOT, "%02d", i));

        TextView separador = new TextView(context);
        separador.setText(" : ");
        separador.setTextSize(28f);
        separador.setTextColor(ContextCompat.getColor(context, R.color.vital_navy));
        separador.setPadding((int) (12 * densidade), 0, (int) (12 * densidade), 0);

        NumberPicker npMinuto = new NumberPicker(context);
        npMinuto.setMinValue(0);
        npMinuto.setMaxValue(59);
        npMinuto.setValue(Math.max(0, Math.min(59, minutoInicial)));
        npMinuto.setWrapSelectorWheel(true); // Loop infinito: 59 -> 00
        npMinuto.setFormatter(i -> String.format(Locale.ROOT, "%02d", i));

        container.addView(npHora);
        container.addView(separador);
        container.addView(npMinuto);

        new AlertDialog.Builder(context)
                .setTitle(titulo)
                .setView(container)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton(textoConfirmar, (d, w) ->
                        callback.onHoraEscolhida(npHora.getValue(), npMinuto.getValue()))
                .show();
    }
}
