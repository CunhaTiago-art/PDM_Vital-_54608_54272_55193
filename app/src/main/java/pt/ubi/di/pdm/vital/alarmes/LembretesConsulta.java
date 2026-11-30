package pt.ubi.di.pdm.vital.alarmes;

import java.util.ArrayList;
import java.util.List;

import pt.ubi.di.pdm.vital.data.model.Consulta;

/**
 * Contas dos lembretes de consultas, sem nada de Android, para poderem ser
 * testadas sem emulador.
 *
 * O lembrete de uma consulta toca `lembreteMinutos` antes da hora marcada
 * (60 = 1 hora, 1440 = 1 dia, 10080 = 1 semana), como foi escolhido no ecrã
 * Marcar Consulta.
 */
public final class LembretesConsulta {

    private LembretesConsulta() {
    }

    /** Instante em que o lembrete desta consulta deve tocar. */
    public static long momentoDoLembrete(Consulta consulta) {
        return consulta.getDataHora() - Math.max(0, consulta.getLembreteMinutos()) * 60_000L;
    }

    /**
     * Instante do próximo lembrete ainda por tocar (estritamente depois de `agora`),
     * ou 0 se não houver nenhum.
     *
     * Um lembrete cuja hora já passou não é agendado: uma consulta marcada para
     * daqui a dois dias com lembrete de "1 semana" não acorda ninguém — a pessoa
     * acabou de a marcar, já sabe que ela existe.
     */
    public static long proximoMomento(List<Consulta> consultas, long agora) {
        long proximo = 0;
        for (Consulta c : consultas) {
            long momento = momentoDoLembrete(c);
            if (momento > agora && c.getDataHora() > agora
                    && (proximo == 0 || momento < proximo)) {
                proximo = momento;
            }
        }
        return proximo;
    }

    /** Consultas cujo lembrete cai em [inicio, fim] e que ainda não aconteceram. */
    public static List<Consulta> porAvisar(List<Consulta> consultas, long inicio, long fim) {
        List<Consulta> resultado = new ArrayList<>();
        for (Consulta c : consultas) {
            long momento = momentoDoLembrete(c);
            if (momento >= inicio && momento <= fim && c.getDataHora() >= fim) {
                resultado.add(c);
            }
        }
        return resultado;
    }
}
