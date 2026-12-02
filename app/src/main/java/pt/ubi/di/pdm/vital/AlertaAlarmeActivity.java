package pt.ubi.di.pdm.vital;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;

import pt.ubi.di.pdm.vital.data.model.EstadoToma;
import pt.ubi.di.pdm.vital.data.model.TomaDeHoje;
import pt.ubi.di.pdm.vital.ui.dashboard.DashboardViewModel;
import pt.ubi.di.pdm.vital.util.DataUtil;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;
import pt.ubi.di.pdm.vital.util.FotosUtil;

/**
 * Ecrã de alarme: "HORA DA MEDICAÇÃO".
 *
 * Aberto pela notificação do alarme (ver pacote alarmes), com o id da toma no
 * Intent. Com o ecrã bloqueado aparece por cima dele e acende o ecrã
 * (showWhenLocked/turnScreenOn no manifest). Sem esse id — por exemplo quando
 * se chega aqui pelo atalho do dashboard — usa a próxima toma pendente.
 */
public class AlertaAlarmeActivity extends AppCompatActivity {

    /** Chave do Intent com o id do registo de toma. */
    public static final String EXTRA_REGISTO_ID = "registoId";

    public static final int MINUTOS_ADIAR = 10;

    private DashboardViewModel modelo;
    private TomaDeHoje toma;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alerta_alarme);
        EnquadramentoEcra.aplicarFundoEscuro(this);

        modelo = new ViewModelProvider(this).get(DashboardViewModel.class);

        TextView tvHora = findViewById(R.id.tvAlertaHora);
        TextView tvNome = findViewById(R.id.tvAlertaNomeMed);
        TextView tvDose = findViewById(R.id.tvAlertaDoseMed);
        ImageView ivFoto = findViewById(R.id.ivFotoMedicamentoAlerta);
        View tvFotoPlaceholder = findViewById(R.id.tvFotoMedicamentoAlerta);

        long pedido = getIntent().getLongExtra(EXTRA_REGISTO_ID, 0L);

        // Vindo do alarme, mostra exatamente a toma que tocou — mesmo que haja
        // outra à mesma hora. Vindo do atalho do dashboard, vale a próxima toma.
        LiveData<TomaDeHoje> origem = pedido != 0
                ? modelo.getToma(pedido)
                : modelo.getProximaToma();

        origem.observe(this, proxima -> {
            if (pedido != 0 && jaTratada(proxima)) {
                // A toma foi confirmada ou adiada noutro sítio (botão da notificação,
                // dashboard): este alarme já não tem nada para mostrar.
                finish();
                return;
            }
            if (proxima != null && proxima.registo.getEstado() == EstadoToma.TOMADA) {
                proxima = null;
            }
            toma = proxima;
            if (proxima == null) {
                tvHora.setText("--:--");
                tvNome.setText("Sem tomas por confirmar");
                tvDose.setText("");
                FotosUtil.mostrarFotoOuPlaceholder(ivFoto, tvFotoPlaceholder, null);
                return;
            }
            tvHora.setText(DataUtil.formatarHora(proxima.registo.getDataPrevista()));
            tvNome.setText(proxima.getNomeCompleto());
            tvDose.setText(proxima.getDescricao());
            FotosUtil.mostrarFotoOuPlaceholder(ivFoto, tvFotoPlaceholder, proxima.fotoUri);
        });

        findViewById(R.id.btnConfirmarToma).setOnClickListener(v -> {
            if (toma == null) {
                finish();
                return;
            }
            if (!modelo.podeConfirmar(toma)) {
                Toast.makeText(this, "Ainda não são horas desta toma.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            modelo.confirmar(toma.registo.getId());
            Toast.makeText(this, "Toma registada.", Toast.LENGTH_SHORT).show();
            finish();
        });

        findViewById(R.id.btnAdiarToma).setOnClickListener(v -> {
            if (toma == null) {
                finish();
                return;
            }
            if (!modelo.podeConfirmar(toma)) {
                Toast.makeText(this, "Ainda não são horas desta toma.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            modelo.adiar(toma.registo.getId(), MINUTOS_ADIAR);
            Toast.makeText(this, "Adiado " + MINUTOS_ADIAR + " minutos.",
                    Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    /** Tomada, ou adiada para mais tarde (o alarme volta a abrir este ecrã quando for hora). */
    private static boolean jaTratada(TomaDeHoje t) {
        if (t == null) {
            return true;
        }
        EstadoToma estado = t.registo.getEstado();
        return estado == EstadoToma.TOMADA || estado == EstadoToma.FALHADA
                || (estado == EstadoToma.ADIADA
                    && t.registo.getDataPrevista() > System.currentTimeMillis() + 60_000L);
    }
}
