package pt.ubi.di.pdm.vital.util;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/**
 * Abre o marcador telefónico com o número já escrito.
 *
 * Usa ACTION_DIAL e não ACTION_CALL: a pessoa só tem de carregar no botão verde,
 * mas um toque acidental nunca inicia uma chamada sozinho, e não é preciso pedir
 * a permissão perigosa CALL_PHONE. Partilhado pelo ecrã Emergência e pelo
 * atalho SOS do dashboard.
 */
public final class Chamadas {

    private Chamadas() {
    }

    /** Devolve false se não houver número ou o aparelho não tiver marcador. */
    public static boolean ligar(Context contexto, String numero) {
        if (numero == null || numero.trim().isEmpty()) {
            Toast.makeText(contexto, "Este contacto não tem número.", Toast.LENGTH_LONG).show();
            return false;
        }
        Intent marcador = new Intent(Intent.ACTION_DIAL,
                Uri.parse("tel:" + numero.replaceAll("\\s+", "")));
        try {
            contexto.startActivity(marcador);
            return true;
        } catch (ActivityNotFoundException e) {
            // Mais fiável do que resolveActivity(): tenta mesmo abrir o marcador
            // e só desiste se o sistema confirmar que não há nenhum.
            Toast.makeText(contexto, "Este aparelho não tem aplicação de telefone.",
                    Toast.LENGTH_LONG).show();
            return false;
        }
    }
}
