package pt.ubi.di.pdm.vital.data;

import android.util.Log;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import pt.ubi.di.pdm.vital.data.dao.MedicamentoDao;
import pt.ubi.di.pdm.vital.data.dao.RegistoTomaDao;
import pt.ubi.di.pdm.vital.data.model.EstadoToma;
import pt.ubi.di.pdm.vital.data.model.Horario;
import pt.ubi.di.pdm.vital.data.model.MedicamentoComHorarios;
import pt.ubi.di.pdm.vital.data.model.RegistoToma;
import pt.ubi.di.pdm.vital.util.DataUtil;
import pt.ubi.di.pdm.vital.util.DiasSemana;

/**
 * Gera os registos concretos de tomas a partir das prescrições ativas.
 * Carrega as tomas existentes da janela numa única consulta SQL para evitar queries N+1.
 */
public final class GeradorDeTomas {

    private static final String TAG = "GeradorDeTomas";

    public static final int DIAS_A_GERAR = 14;
    static final long JANELA_TOMA_ADIADA_MS = 12 * 60 * 60 * 1000L;

    private GeradorDeTomas() {
    }

    /** Gera as tomas em falta para os próximos dias. Chamar fora da thread principal. */
    public static int gerar(AppDatabase bd) {
        return gerar(bd, DIAS_A_GERAR);
    }

    public static int gerar(AppDatabase bd, int dias) {
        if (dias <= 0) {
            return 0;
        }
        MedicamentoDao medicamentoDao = bd.medicamentoDao();
        RegistoTomaDao tomaDao = bd.registoTomaDao();

        List<MedicamentoComHorarios> prescricoes = medicamentoDao.listarComHorarios();
        if (prescricoes == null || prescricoes.isEmpty()) {
            return 0;
        }

        LocalDate hoje = LocalDate.now();
        long inicioJanela = DataUtil.paraMillis(hoje.atStartOfDay());
        long fimJanela = DataUtil.paraMillis(hoje.plusDays(dias).atStartOfDay()) + JANELA_TOMA_ADIADA_MS;

        // Uma única leitura SQL substitui dezenas/centenas de consultas individuais.
        List<RegistoToma> existentes = tomaDao.listarEntre(inicioJanela, fimJanela);
        Map<Long, List<Long>> datasPorHorario = new HashMap<>();
        Map<Long, Set<Long>> datasPorMedicamento = new HashMap<>();
        for (RegistoToma r : existentes) {
            datasPorHorario.computeIfAbsent(r.getHorarioId(), k -> new ArrayList<>())
                    .add(r.getDataPrevista());
            datasPorMedicamento.computeIfAbsent(r.getMedicamentoId(), k -> new HashSet<>())
                    .add(r.getDataPrevista());
        }

        List<RegistoToma> novas = new ArrayList<>();
        for (MedicamentoComHorarios prescricao : prescricoes) {
            if (prescricao.medicamento == null || prescricao.horarios == null) {
                continue;
            }
            long medId = prescricao.medicamento.getId();
            Set<Long> datasMed = datasPorMedicamento.get(medId);

            for (int i = 0; i < dias; i++) {
                LocalDate dia = hoje.plusDays(i);
                if (!DiasSemana.contem(prescricao.medicamento.getDiasSemana(), dia.getDayOfWeek())) {
                    continue;
                }
                for (Horario horario : prescricao.horarios) {
                    long dataPrevista = DataUtil.combinar(dia, horario.getMinutosDoDia());
                    if ((datasMed != null && datasMed.contains(dataPrevista))
                            || existeNaJanela(datasPorHorario.get(horario.getId()), dataPrevista)) {
                        continue;
                    }
                    RegistoToma toma = new RegistoToma();
                    toma.setMedicamentoId(medId);
                    toma.setHorarioId(horario.getId());
                    toma.setDataPrevista(dataPrevista);
                    toma.setEstado(EstadoToma.PENDENTE);
                    novas.add(toma);
                }
            }
        }

        if (!novas.isEmpty()) {
            tomaDao.inserirVarios(novas);
            Log.d(TAG, "Foram geradas " + novas.size() + " tomas.");
        }
        return novas.size();
    }

    private static boolean existeNaJanela(List<Long> datasHorario, long dataPrevista) {
        if (datasHorario == null) {
            return false;
        }
        long fim = dataPrevista + JANELA_TOMA_ADIADA_MS;
        for (Long existente : datasHorario) {
            if (existente >= dataPrevista && existente < fim) {
                return true;
            }
        }
        return false;
    }
}
