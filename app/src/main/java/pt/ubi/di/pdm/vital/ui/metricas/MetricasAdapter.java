package pt.ubi.di.pdm.vital.ui.metricas;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import pt.ubi.di.pdm.vital.R;
import pt.ubi.di.pdm.vital.data.model.MetricaSaude;
import pt.ubi.di.pdm.vital.util.DataUtil;

/** Histórico de medições, da mais recente para trás. */
public class MetricasAdapter extends RecyclerView.Adapter<MetricasAdapter.LinhaViewHolder> {

    private final List<MetricaSaude> metricas = new ArrayList<>();
    private LocalDate hoje = LocalDate.now();

    public void submeter(List<MetricaSaude> novas) {
        hoje = LocalDate.now();
        final List<MetricaSaude> listaNova = novas == null
                ? new ArrayList<>() : new ArrayList<>(novas);
        final List<MetricaSaude> listaAntiga = new ArrayList<>(metricas);

        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return listaAntiga.size();
            }

            @Override
            public int getNewListSize() {
                return listaNova.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPos, int newPos) {
                return listaAntiga.get(oldPos).getId() == listaNova.get(newPos).getId();
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                MetricaSaude a = listaAntiga.get(oldPos);
                MetricaSaude b = listaNova.get(newPos);
                return a.getDataHora() == b.getDataHora()
                        && a.getTipo() == b.getTipo()
                        && Double.compare(a.getValor(), b.getValor()) == 0;
            }
        });

        metricas.clear();
        metricas.addAll(listaNova);
        diff.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public LinhaViewHolder onCreateViewHolder(@NonNull ViewGroup pai, int tipo) {
        View vista = LayoutInflater.from(pai.getContext())
                .inflate(R.layout.item_metrica, pai, false);
        return new LinhaViewHolder(vista);
    }

    @Override
    public void onBindViewHolder(@NonNull LinhaViewHolder holder, int posicao) {
        MetricaSaude metrica = metricas.get(posicao);

        holder.quando.setText(descreverQuando(metrica.getDataHora()));
        holder.tipo.setText(metrica.getTipo().getEtiqueta());
        holder.valor.setText(formatar(metrica));
    }

    /** Sem casas decimais: nenhuma destas métricas as usa na prática. */
    private String formatar(MetricaSaude metrica) {
        return Math.round(metrica.getValor()) + " " + metrica.getTipo().getUnidade();
    }

    private String descreverQuando(long millis) {
        LocalDate dia = DataUtil.paraDataHora(millis).toLocalDate();

        String etiqueta;
        if (dia.equals(hoje)) {
            etiqueta = "Hoje";
        } else if (dia.equals(hoje.minusDays(1))) {
            etiqueta = "Ontem";
        } else {
            etiqueta = DataUtil.formatarDataCurta(millis);
        }
        return etiqueta + "\n" + DataUtil.formatarHora(millis);
    }

    @Override
    public int getItemCount() {
        return metricas.size();
    }

    static class LinhaViewHolder extends RecyclerView.ViewHolder {

        final TextView quando;
        final TextView tipo;
        final TextView valor;

        LinhaViewHolder(@NonNull View vista) {
            super(vista);
            quando = vista.findViewById(R.id.tvMetricaQuando);
            tipo = vista.findViewById(R.id.tvMetricaTipo);
            valor = vista.findViewById(R.id.tvMetricaValor);
        }
    }
}
