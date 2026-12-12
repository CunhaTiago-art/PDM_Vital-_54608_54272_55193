package pt.ubi.di.pdm.vital.ui.duvidas;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import pt.ubi.di.pdm.vital.R;
import pt.ubi.di.pdm.vital.data.model.DuvidaResumo;

/** Lista do ecrã Ajuda. */
public class DuvidasAdapter extends RecyclerView.Adapter<DuvidasAdapter.LinhaViewHolder> {

    public interface AoTocar {
        void aoTocar(DuvidaResumo item);
    }

    private final List<DuvidaResumo> duvidas = new ArrayList<>();
    private final AoTocar escuta;

    public DuvidasAdapter(AoTocar escuta) {
        this.escuta = escuta;
    }

    public void submeter(List<DuvidaResumo> novas) {
        final List<DuvidaResumo> listaNova = novas == null
                ? new ArrayList<>() : new ArrayList<>(novas);
        final List<DuvidaResumo> listaAntiga = new ArrayList<>(duvidas);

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
                return listaAntiga.get(oldPos).duvida.getId()
                        == listaNova.get(newPos).duvida.getId();
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                DuvidaResumo a = listaAntiga.get(oldPos);
                DuvidaResumo b = listaNova.get(newPos);
                return a.numRespostas == b.numRespostas
                        && a.duvida.isResolvida() == b.duvida.isResolvida()
                        && Objects.equals(a.duvida.getTitulo(), b.duvida.getTitulo());
            }
        });

        duvidas.clear();
        duvidas.addAll(listaNova);
        diff.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public LinhaViewHolder onCreateViewHolder(@NonNull ViewGroup pai, int tipo) {
        View vista = LayoutInflater.from(pai.getContext())
                .inflate(R.layout.item_duvida, pai, false);
        return new LinhaViewHolder(vista);
    }

    @Override
    public void onBindViewHolder(@NonNull LinhaViewHolder holder, int posicao) {
        DuvidaResumo item = duvidas.get(posicao);

        holder.titulo.setText(item.duvida.getTitulo());

        String respostas = item.numRespostas
                + (item.numRespostas == 1 ? " resposta" : " respostas");

        if (item.duvida.isResolvida()) {
            holder.estado.setText("✓ Resolvido · " + respostas);
            holder.estado.setTextColor(ContextCompat.getColor(
                    holder.itemView.getContext(), R.color.vital_green));
        } else {
            holder.estado.setText("Por resolver · " + respostas);
            holder.estado.setTextColor(ContextCompat.getColor(
                    holder.itemView.getContext(), R.color.vital_gray));
        }

        holder.itemView.setOnClickListener(v -> {
            if (escuta != null) {
                escuta.aoTocar(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return duvidas.size();
    }

    static class LinhaViewHolder extends RecyclerView.ViewHolder {

        final TextView titulo;
        final TextView estado;

        LinhaViewHolder(@NonNull View vista) {
            super(vista);
            titulo = vista.findViewById(R.id.tvPerguntaTitulo);
            estado = vista.findViewById(R.id.tvPerguntaEstado);
        }
    }
}
