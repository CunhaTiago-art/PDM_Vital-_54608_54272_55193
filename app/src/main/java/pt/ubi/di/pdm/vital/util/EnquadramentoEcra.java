package pt.ubi.di.pdm.vital.util;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Enquadra cada ecrã nas dimensões reais do telemóvel (barras de estado e navegação,
 * recortes de câmara/notch e teclado virtual), evitando que o conteúdo fique
 * cortado ou sobreposto em qualquer modelo de dispositivo.
 */
public final class EnquadramentoEcra {

    private EnquadramentoEcra() {
    }

    /** Aplica enquadramento edge-to-edge para ecrãs de fundo claro (ícones escuros nas barras). */
    public static void aplicar(ComponentActivity activity) {
        aplicarInterno(activity, false);
    }

    /** Aplica enquadramento edge-to-edge para ecrãs de fundo escuro/colorido (ícones brancos nas barras). */
    public static void aplicarFundoEscuro(ComponentActivity activity) {
        aplicarInterno(activity, true);
    }

    private static void aplicarInterno(ComponentActivity activity, boolean fundoEscuro) {
        SystemBarStyle estilo = fundoEscuro
                ? SystemBarStyle.dark(Color.TRANSPARENT)
                : SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT);

        EdgeToEdge.enable(activity, estilo, estilo);

        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null || content.getChildCount() == 0) {
            return;
        }
        View raiz = content.getChildAt(0);
        if (raiz == null) {
            return;
        }

        final int padEsq = raiz.getPaddingLeft();
        final int padTopo = raiz.getPaddingTop();
        final int padDir = raiz.getPaddingRight();
        final int padFundo = raiz.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(raiz, (v, insets) -> {
            Insets barras = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout()
                            | WindowInsetsCompat.Type.ime()
            );
            v.setPadding(
                    padEsq + barras.left,
                    padTopo + barras.top,
                    padDir + barras.right,
                    padFundo + barras.bottom
            );
            return insets;
        });

        ViewCompat.requestApplyInsets(raiz);
    }
}
