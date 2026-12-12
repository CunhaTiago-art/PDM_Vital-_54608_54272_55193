package pt.ubi.di.pdm.vital.ui.consultas;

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
import pt.ubi.di.pdm.vital.data.model.Consulta;
import pt.ubi.di.pdm.vital.data.model.ConsultaComAcompanhante;
import pt.ubi.di.pdm.vital.data.model.EstadoConsulta;
import pt.ubi.di.pdm.vital.util.DataUtil;

/** Lista de consultas: as que estão para vir e as que já se realizaram. */
public class ConsultasAdapter extends RecyclerView.Adapter<ConsultasAdapter.CartaoViewHolder> {

    public interface AoApagar {
        void aoApagar(Consulta consulta);
    }

    public interface AoEditar {
        void aoEditar(Consulta consulta);
    }

    private final List<ConsultaComAcompanhante> consultas = new ArrayList<>();
    private final AoApagar aoApagar;
    private final AoEditar aoEditar;

    public ConsultasAdapter(AoApagar aoApagar, AoEditar aoEditar) {
        this.aoApagar = aoApagar;
        this.aoEditar = aoEditar;
    }

    public void submeter(List<ConsultaComAcompanhante> novas) {
        final List<ConsultaComAcompanhante> listaNova = novas == null
                ? new ArrayList<>() : new ArrayList<>(novas);
        final List<ConsultaComAcompanhante> listaAntiga = new ArrayList<>(consultas);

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
                return listaAntiga.get(oldPos).consulta.getId()
                        == listaNova.get(newPos).consulta.getId();
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                ConsultaComAcompanhante a = listaAntiga.get(oldPos);
                ConsultaComAcompanhante b = listaNova.get(newPos);
                return a.consulta.getDataHora() == b.consulta.getDataHora()
                        && a.consulta.getEstado() == b.consulta.getEstado()
                        && Objects.equals(a.consulta.getEspecialidade(), b.consulta.getEspecialidade())
                        && Objects.equals(a.consulta.getLocal(), b.consulta.getLocal())
                        && Objects.equals(a.acompanhanteNome, b.acompanhanteNome);
            }
        });

        consultas.clear();
        consultas.addAll(listaNova);
        diff.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public CartaoViewHolder onCreateViewHolder(@NonNull ViewGroup pai, int tipo) {
        View vista = LayoutInflater.from(pai.getContext())
                .inflate(R.layout.item_consulta, pai, false);
        return new CartaoViewHolder(vista);
    }

    @Override
    public void onBindViewHolder(@NonNull CartaoViewHolder holder, int posicao) {
        ConsultaComAcompanhante item = consultas.get(posicao);
        Consulta consulta = item.consulta;

        boolean cancelada = consulta.getEstado() == EstadoConsulta.CANCELADA;
        boolean passada = consulta.getEstado() != EstadoConsulta.AGENDADA
                || consulta.getDataHora() < System.currentTimeMillis();

        holder.estado.setVisibility(View.VISIBLE);
        if (cancelada) {
            holder.estado.setText("CANCELADA");
            holder.estado.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                    R.color.vital_red));
        } else {
            holder.estado.setText(passada ? "PASSADA" : "AGENDADA");
            holder.estado.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                    passada ? R.color.vital_gray : R.color.vital_green));
        }

        holder.dataHora.setText(DataUtil.formatarDiaSemana(consulta.getDataHora())
                + " · " + DataUtil.formatarHora(consulta.getDataHora()));
        holder.tipo.setText(consulta.getEspecialidade());
        holder.detalhe.setText(descrever(item));

        // Tocar no cartão abre a consulta para editar, quando quem usa o
        // adaptador quiser isso. Sem callback, o cartão não reage ao toque.
        holder.itemView.setClickable(aoEditar != null);
        holder.itemView.setOnClickListener(aoEditar != null
                ? v -> aoEditar.aoEditar(consulta)
                : null);

        if (holder.btnApagar != null) {
            holder.btnApagar.setVisibility(aoApagar != null ? View.VISIBLE : View.GONE);
            holder.btnApagar.setOnClickListener(aoApagar != null
                    ? v -> aoApagar.aoApagar(consulta)
                    : null);
        }
    }

    /** "Centro de Saúde · Acompanha: Ana" — só com o que estiver preenchido. */
    private String descrever(ConsultaComAcompanhante item) {
        StringBuilder sb = new StringBuilder();
        String local = item.consulta.getLocal();
        if (local != null && !local.trim().isEmpty()) {
            sb.append(local);
        }
        if (item.acompanhanteNome != null) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append("Acompanha: ").append(item.acompanhanteNome);
        }
        return sb.length() == 0 ? "Sem detalhes" : sb.toString();
    }

    @Override
    public int getItemCount() {
        return consultas.size();
    }

    static class CartaoViewHolder extends RecyclerView.ViewHolder {

        final TextView estado;
        final TextView dataHora;
        final TextView tipo;
        final TextView detalhe;
        final View btnApagar;

        CartaoViewHolder(@NonNull View vista) {
            super(vista);
            estado = vista.findViewById(R.id.tvConsultaEstado);
            dataHora = vista.findViewById(R.id.tvConsultaDataHora);
            tipo = vista.findViewById(R.id.tvConsultaTipo);
            detalhe = vista.findViewById(R.id.tvConsultaDetalhe);
            btnApagar = vista.findViewById(R.id.btnApagarConsultaItem);
        }
    }
}
