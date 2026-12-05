package pt.ubi.di.pdm.vital;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.model.TomaDeHoje;
import pt.ubi.di.pdm.vital.util.Chamadas;
import pt.ubi.di.pdm.vital.util.DataUtil;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;
import pt.ubi.di.pdm.vital.ui.dashboard.DashboardViewModel;
import pt.ubi.di.pdm.vital.ui.dashboard.TomasHojeAdapter;

/**
 * Dashboard. Tudo o que aqui se vê vem da base de dados local:
 * a próxima toma por confirmar, a lista das tomas de hoje e o estado de cada uma.
 * O botão "JÁ TOMEI" grava a confirmação no Room, e a lista reage sozinha.
 */
public class MainActivity extends AppCompatActivity {

    /** De quanto em quanto tempo o botão e a lista são recalculados com a hora atual. */
    private static final long INTERVALO_RELOGIO_MS = 30_000L;

    private DashboardViewModel modelo;
    private TomaDeHoje proxima;
    private boolean modoCuidador;

    private TomasHojeAdapter adaptador;
    private MaterialButton btnJaTomei;
    /** Dia que o ecrã está a mostrar; a lista "Hoje" foi pedida para este dia. */
    private LocalDate diaDoEcra;

    /**
     * "Ainda não são horas", "Em breve" e "Por confirmar" dependem da hora atual,
     * não da base de dados. Sem este relógio, quem deixasse a app aberta às 7h00
     * para a toma das 8h00 continuava a ver o botão desativado às 7h45.
     */
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private final Runnable tique = new Runnable() {
        @Override
        public void run() {
            if (proxima != null) {
                atualizarBotao(btnJaTomei, proxima);
            }
            adaptador.notifyDataSetChanged();
            relogio.postDelayed(this, INTERVALO_RELOGIO_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        EnquadramentoEcra.aplicar(this);

        modelo = new ViewModelProvider(this).get(DashboardViewModel.class);

        TextView tvData = findViewById(R.id.tvDataHoje);
        TextView tvHora = findViewById(R.id.tvHoraToma);
        TextView tvNome = findViewById(R.id.tvNomeRemedio);
        TextView tvInstrucao = findViewById(R.id.tvInstrucaoRemedio);
        btnJaTomei = findViewById(R.id.btnJaTomeiDashboard);
        View cardProxima = findViewById(R.id.cardProximaToma);
        RecyclerView rvHoje = findViewById(R.id.rvTomasHoje);

        diaDoEcra = LocalDate.now();
        tvData.setText(dataDeHoje());
        configurarModoPerfil();
        pedirPermissaoNotificacoes();

        // ---------- Lista "Hoje" ----------
        adaptador = new TomasHojeAdapter(this::perguntarSeConfirma);
        rvHoje.setLayoutManager(new LinearLayoutManager(this));
        rvHoje.setAdapter(adaptador);
        modelo.getTomasDeHoje().observe(this, adaptador::submeter);

        // ---------- Cartão "Próxima toma" ----------
        modelo.getProximaToma().observe(this, toma -> {
            proxima = toma;
            if (toma == null) {
                // Nada por tomar: não faz sentido mostrar um botão de confirmação.
                tvHora.setText("--:--");
                tvNome.setText("Sem tomas por confirmar");
                tvInstrucao.setText("Está tudo em dia");
                btnJaTomei.setVisibility(View.GONE);
                return;
            }
            tvHora.setText(DataUtil.formatarHora(toma.registo.getDataPrevista()));
            tvNome.setText(toma.getNomeCompleto());
            tvInstrucao.setText(toma.getDescricao());
            btnJaTomei.setVisibility(View.VISIBLE);
            atualizarBotao(btnJaTomei, toma);
        });

        btnJaTomei.setOnClickListener(v -> {
            if (proxima == null) {
                return;
            }
            // Segunda barreira, além do botão desativado: uma toma nunca é
            // confirmada fora da sua janela, aconteça o que acontecer na interface.
            if (!modelo.podeConfirmar(proxima)) {
                Toast.makeText(this,
                        "Ainda não são horas. A próxima toma é às "
                                + DataUtil.formatarHora(proxima.registo.getDataPrevista()) + ".",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (modoCuidador) {
                perguntarSeConfirma(proxima);
                return;
            }
            modelo.confirmar(proxima.registo.getId());
            Toast.makeText(this,
                    proxima.getNomeCompleto() + " registado.",
                    Toast.LENGTH_SHORT).show();
        });

        // ---------- Navegação ----------
        findViewById(R.id.btnAbrirCaixa).setOnClickListener(v ->
                startActivity(new Intent(this, CaixaRemediosActivity.class)));

        // SOS: um toque abre o ecrã Emergência (contactos e 112);
        // em Modo Idoso, premir sem largar abre logo o marcador com o contacto principal.
        View btnSos = findViewById(R.id.btnSos);
        btnSos.setOnClickListener(v ->
                startActivity(new Intent(this, EmergenciaActivity.class)));
        if (!modoCuidador) {
            btnSos.setOnLongClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                ligarContactoPrincipal();
                return true;
            });
        }

        findViewById(R.id.btnComunidade).setOnClickListener(v ->
                startActivity(new Intent(this, ComunidadeActivity.class)));

        // Atalho de teste: premir sem largar o cartão abre o ecrã de Alarme Ativo
        cardProxima.setOnLongClickListener(v -> {
            startActivity(new Intent(this, AlertaAlarmeActivity.class));
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Passou a meia-noite com a app aberta: a lista "Hoje" ainda é a de ontem.
        if (!LocalDate.now().equals(diaDoEcra)) {
            recreate();
            return;
        }
        // Tomas que passaram a tolerância ficam "Não tomado", gera os dias seguintes
        // e reagenda o alarme. Até aqui isto só acontecia quando a app arrancava.
        modelo.atualizarEstados();
        relogio.removeCallbacks(tique);
        relogio.post(tique);
    }

    @Override
    protected void onPause() {
        super.onPause();
        relogio.removeCallbacks(tique);
    }

    /**
     * Tocar numa toma da lista "Hoje" permite confirmá-la mais tarde,
     * incluindo uma que já tenha sido dada como falhada. Pede confirmação
     * primeiro, porque é um toque fácil de dar sem querer.
     */
    private void perguntarSeConfirma(TomaDeHoje toma) {
        if (!modelo.podeConfirmar(toma)) {
            Toast.makeText(this,
                    "Ainda não são horas desta toma.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        String atraso = pt.ubi.di.pdm.vital.data.VitalRepository.descreverAtraso(
                toma.registo.getDataPrevista(), System.currentTimeMillis());

        String mensagem = "Marcar " + toma.getNomeCompleto() + " das "
                + DataUtil.formatarHora(toma.registo.getDataPrevista()) + " como tomado?";
        if (atraso != null) {
            mensagem += "\n\nFicará registado " + atraso + ".";
        }

        new AlertDialog.Builder(this)
                .setTitle("Confirmar toma")
                .setMessage(mensagem)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Sim, tomei", (d, w) -> modelo.confirmar(toma.registo.getId()))
                .show();
    }

    private void configurarModoPerfil() {
        SessionManager sessao = new SessionManager(this);
        modoCuidador = !sessao.isIdoso();

        String nome = sessao.getNome();
        if (nome == null || nome.trim().isEmpty()) {
            nome = sessao.getPerfil();
        }

        MaterialCardView cardBarra = findViewById(R.id.cardBarraPerfil);
        TextView tvModoPerfil = findViewById(R.id.tvModoPerfil);
        MaterialButton btnTrocar = findViewById(R.id.btnTrocarPerfil);
        ImageButton btnDefinicoes = findViewById(R.id.btnDefinicoes);
        View layoutAtalhosCuidador = findViewById(R.id.layoutAtalhosCuidador);
        MaterialCardView cardProxima = findViewById(R.id.cardProximaToma);
        TextView tvEtiqueta = findViewById(R.id.tvEtiquetaProximaToma);
        MaterialButton btnJaTomei = findViewById(R.id.btnJaTomeiDashboard);

        btnTrocar.setOnClickListener(v -> {
            Intent intent = new Intent(this, EntradaActivity.class);
            intent.putExtra(EntradaActivity.EXTRA_TROCAR_PERFIL, true);
            startActivity(intent);
            finish();
        });

        btnDefinicoes.setOnClickListener(v ->
                startActivity(new Intent(this, DefinicoesActivity.class)));

        if (modoCuidador) {
            int navy = ContextCompat.getColor(this, R.color.vital_navy);
            int branco = ContextCompat.getColor(this, R.color.white);

            cardBarra.setCardBackgroundColor(navy);
            tvModoPerfil.setTextColor(branco);
            tvModoPerfil.setText("Modo Cuidador · " + nome);
            btnTrocar.setTextColor(branco);
            btnDefinicoes.setImageTintList(ColorStateList.valueOf(branco));

            layoutAtalhosCuidador.setVisibility(View.VISIBLE);
            cardProxima.setStrokeColor(navy);
            tvEtiqueta.setText("PRÓXIMA TOMA DO UTENTE");
            tvEtiqueta.setTextColor(navy);
            btnJaTomei.setBackgroundTintList(ColorStateList.valueOf(navy));

            MaterialButton btnSos = findViewById(R.id.btnSos);
            btnSos.setBackgroundTintList(ColorStateList.valueOf(navy));
            btnSos.setText("Contactos");
            btnSos.setAllCaps(false);
            btnSos.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
            btnSos.setOnLongClickListener(null);
            btnSos.setLongClickable(false);
            btnSos.setOnClickListener(v ->
                    startActivity(new Intent(this, EmergenciaActivity.class)));

            findViewById(R.id.btnCuidadorHistorial).setOnClickListener(v ->
                    startActivity(new Intent(this, HistorialActivity.class)));
            findViewById(R.id.btnCuidadorConsultas).setOnClickListener(v ->
                    startActivity(new Intent(this, ConsultasActivity.class)));
            findViewById(R.id.btnCuidadorChat).setOnClickListener(v ->
                    startActivity(new Intent(this, ChatFamiliaActivity.class)));
        } else {
            tvModoPerfil.setText("Olá, " + nome + " · Modo Idoso");
            btnDefinicoes.setImageTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(this, R.color.vital_navy)));
            layoutAtalhosCuidador.setVisibility(View.GONE);
        }
    }

    /**
     * O botão só fica disponível quando a toma está mesmo a chegar.
     * Fora de horas mostra porquê, em vez de ficar apagado sem explicação —
     * um botão cinzento e mudo não diz nada a quem o está a usar.
     */
    private void atualizarBotao(MaterialButton botao, TomaDeHoje toma) {
        if (modelo.podeConfirmar(toma)) {
            botao.setEnabled(true);
            botao.setAlpha(1f);
            botao.setText(modoCuidador ? "Registar toma pelo idoso" : "✓  JÁ TOMEI");
        } else {
            botao.setEnabled(false);
            botao.setAlpha(0.45f);
            botao.setText("Ainda não são horas");
        }
    }

    /**
     * Chamada rápida de emergência: marcador já com o número do contacto principal.
     * Se ainda não houver contacto principal com número, abre o ecrã Emergência,
     * onde está sempre o 112.
     */
    private void ligarContactoPrincipal() {
        modelo.obterContactoPrincipal(contacto -> runOnUiThread(() -> {
            if (isFinishing()) {
                return;
            }
            String numero = contacto == null ? null : contacto.getTelefone();
            if (numero == null || numero.trim().isEmpty()) {
                startActivity(new Intent(this, EmergenciaActivity.class));
                return;
            }
            Toast.makeText(this, "A ligar a " + contacto.getNome() + "…",
                    Toast.LENGTH_SHORT).show();
            Chamadas.ligar(this, numero);
        }));
    }

    /** Resposta ao pedido de permissão de notificações. */
    private final ActivityResultLauncher<String> pedidoNotificacoes =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedida -> {
                if (!concedida) {
                    Toast.makeText(this,
                            "Sem notificações, os lembretes da medicação não vão tocar.",
                            Toast.LENGTH_LONG).show();
                }
            });

    /**
     * A partir do Android 13 as notificações precisam de autorização explícita.
     * Sem ela o alarme dispara na mesma, mas o aviso não aparece.
     */
    private void pedirPermissaoNotificacoes() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            pedidoNotificacoes.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    /** Cabeçalho do dashboard: "Qui, 26 nov". */
    private String dataDeHoje() {
        Locale pt = new Locale("pt", "PT");
        return LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, d MMM", pt));
    }
}
