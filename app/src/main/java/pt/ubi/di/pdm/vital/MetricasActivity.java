package pt.ubi.di.pdm.vital;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.Locale;

import pt.ubi.di.pdm.vital.data.model.MetricaSaude;
import pt.ubi.di.pdm.vital.data.model.TipoMetrica;
import pt.ubi.di.pdm.vital.ui.metricas.MetricasAdapter;
import pt.ubi.di.pdm.vital.ui.metricas.MetricasViewModel;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;

/**
 * Saúde: registo e historial de métricas.
 *
 * Batimento e oxigénio mostram a última medição; passos e água mostram o
 * acumulado do dia, porque é assim que fazem sentido. Os valores possíveis
 * de cada métrica são validados antes de gravar — um batimento de 500 ou
 * uma saturação de 150% são erros de escrita, não medições.
 */
public class MetricasActivity extends AppCompatActivity {

    private MetricasViewModel modelo;

    private MaterialButton btnTudo;
    private MaterialButton btnBatimento;
    private MaterialButton btnOxigenio;
    private MaterialButton btnPassos;
    private MaterialButton btnAgua;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_metricas);
        EnquadramentoEcra.aplicar(this);

        modelo = new ViewModelProvider(this).get(MetricasViewModel.class);

        TextView tvBatimento = findViewById(R.id.tvValorBatimento);
        TextView tvOxigenio = findViewById(R.id.tvValorOxigenio);
        TextView tvPassos = findViewById(R.id.tvValorPassos);
        TextView tvAgua = findViewById(R.id.tvValorAgua);
        RecyclerView lista = findViewById(R.id.rvMetricas);

        MetricasAdapter adaptador = new MetricasAdapter();
        lista.setLayoutManager(new LinearLayoutManager(this));
        lista.setAdapter(adaptador);
        modelo.getTodas().observe(this, adaptador::submeter);

        modelo.getUltimoBatimento().observe(this, m -> mostrarUltima(tvBatimento, m));
        modelo.getUltimoOxigenio().observe(this, m -> mostrarUltima(tvOxigenio, m));
        modelo.getPassosDeHoje().observe(this, total -> mostrarTotal(tvPassos, total, ""));
        modelo.getAguaDeHoje().observe(this, total -> mostrarTotal(tvAgua, total, " ml"));

        findViewById(R.id.btnRegistarBatimento).setOnClickListener(v ->
                pedirValor(TipoMetrica.BATIMENTO, 30, 220));
        findViewById(R.id.btnRegistarOxigenio).setOnClickListener(v ->
                pedirValor(TipoMetrica.OXIGENIO, 50, 100));
        findViewById(R.id.btnRegistarPassos).setOnClickListener(v ->
                pedirValor(TipoMetrica.PASSOS, 1, 100000));
        findViewById(R.id.btnRegistarAgua).setOnClickListener(v ->
                pedirValor(TipoMetrica.AGUA, 10, 3000));

        // ---------- Filtros do historial ----------
        btnTudo = findViewById(R.id.btnFiltroTudoSaude);
        btnBatimento = findViewById(R.id.btnFiltroBatimento);
        btnOxigenio = findViewById(R.id.btnFiltroOxigenio);
        btnPassos = findViewById(R.id.btnFiltroPassos);
        btnAgua = findViewById(R.id.btnFiltroAgua);

        btnTudo.setOnClickListener(v -> filtrar(null));
        btnBatimento.setOnClickListener(v -> filtrar(TipoMetrica.BATIMENTO));
        btnOxigenio.setOnClickListener(v -> filtrar(TipoMetrica.OXIGENIO));
        btnPassos.setOnClickListener(v -> filtrar(TipoMetrica.PASSOS));
        btnAgua.setOnClickListener(v -> filtrar(TipoMetrica.AGUA));

        // O filtro vive no ViewModel, por isso sobrevive a rodar o ecra: aqui
        // so se repinta o que ele ja tem.
        pintarFiltros();

        findViewById(R.id.btnVoltarMetricas).setOnClickListener(v -> finish());
    }

    private void filtrar(TipoMetrica tipo) {
        modelo.filtrar(tipo);
        pintarFiltros();
    }

    private void pintarFiltros() {
        TipoMetrica atual = modelo.getFiltro();
        pintar(btnTudo, atual == null);
        pintar(btnBatimento, atual == TipoMetrica.BATIMENTO);
        pintar(btnOxigenio, atual == TipoMetrica.OXIGENIO);
        pintar(btnPassos, atual == TipoMetrica.PASSOS);
        pintar(btnAgua, atual == TipoMetrica.AGUA);
    }

    private void pintar(MaterialButton botao, boolean ativo) {
        int navy = ContextCompat.getColor(this, R.color.vital_navy);
        int branco = ContextCompat.getColor(this, R.color.white);

        botao.setBackgroundTintList(ColorStateList.valueOf(ativo ? navy : branco));
        botao.setTextColor(ativo ? branco : navy);
        botao.setStrokeColor(ColorStateList.valueOf(navy));
        botao.setStrokeWidth(ativo ? 0 : 3);
    }

    private void mostrarUltima(TextView alvo, MetricaSaude metrica) {
        alvo.setText(metrica == null
                ? "—"
                : Math.round(metrica.getValor()) + " " + metrica.getTipo().getUnidade());
    }

    private void mostrarTotal(TextView alvo, Double total, String unidade) {
        long valor = total == null ? 0 : Math.round(total);
        alvo.setText(valor == 0 ? "—" : valor + unidade);
    }

    /**
     * Pede o valor e só aceita o que for plausível para aquela métrica.
     * Sem limites, um engano no teclado entrava no historial clínico como
     * se fosse uma medição verdadeira.
     */
    private void pedirValor(TipoMetrica tipo, int minimo, int maximo) {
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_NUMBER);
        campo.setHint("Entre " + minimo + " e " + maximo + " " + tipo.getUnidade());
        campo.setTextSize(22f);

        int margem = (int) (24 * getResources().getDisplayMetrics().density);
        campo.setPadding(margem, margem, margem, margem);

        new AlertDialog.Builder(this)
                .setTitle(tipo.getEtiqueta())
                .setView(campo)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (d, w) -> guardar(tipo, campo.getText().toString(),
                        minimo, maximo))
                .show();
    }

    private void guardar(TipoMetrica tipo, String texto, int minimo, int maximo) {
        double valor;
        try {
            valor = Double.parseDouble(texto.trim());
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Escreva um número.", Toast.LENGTH_LONG).show();
            return;
        }
        if (valor < minimo || valor > maximo) {
            Toast.makeText(this,
                    "Valor fora do esperado para "
                            + tipo.getEtiqueta().toLowerCase(Locale.getDefault())
                            + " (entre " + minimo + " e " + maximo + ").",
                    Toast.LENGTH_LONG).show();
            return;
        }
        modelo.registar(tipo, valor);
        Toast.makeText(this, tipo.getEtiqueta() + " registado.", Toast.LENGTH_SHORT).show();
    }
}
