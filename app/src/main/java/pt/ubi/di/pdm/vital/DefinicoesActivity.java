package pt.ubi.di.pdm.vital;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

import pt.ubi.di.pdm.vital.alarmes.NotificacoesToma;
import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;

/**
 * Ecrã de Definições: permite verificar e ativar permissões importantes
 * (alarme em ecrã bloqueado e notificações) e consultar/trocar o perfil e família.
 */
public class DefinicoesActivity extends AppCompatActivity {

    private TextView tvEstadoEcraInteiro;
    private MaterialButton btnAtivarEcraInteiro;
    private TextView tvEstadoNotificacoes;
    private MaterialButton btnAtivarNotificacoes;
    private TextView tvPerfilAtual;
    private TextView tvCodigoFamiliaAtual;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_definicoes);
        EnquadramentoEcra.aplicar(this);

        tvEstadoEcraInteiro = findViewById(R.id.tvEstadoEcraInteiro);
        btnAtivarEcraInteiro = findViewById(R.id.btnAtivarEcraInteiro);
        tvEstadoNotificacoes = findViewById(R.id.tvEstadoNotificacoes);
        btnAtivarNotificacoes = findViewById(R.id.btnAtivarNotificacoes);
        tvPerfilAtual = findViewById(R.id.tvPerfilAtual);
        tvCodigoFamiliaAtual = findViewById(R.id.tvCodigoFamiliaAtual);

        findViewById(R.id.btnVoltarDefinicoes).setOnClickListener(v -> finish());

        btnAtivarEcraInteiro.setOnClickListener(v -> abrirDefinicoesEcraInteiro());
        btnAtivarNotificacoes.setOnClickListener(v -> abrirDefinicoesNotificacoes());

        findViewById(R.id.btnTrocarPerfilDefinicoes).setOnClickListener(v -> {
            Intent intent = new Intent(this, EntradaActivity.class);
            intent.putExtra(EntradaActivity.EXTRA_TROCAR_PERFIL, true);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        atualizarEstadoEcraInteiro();
        atualizarEstadoNotificacoes();
        atualizarPerfilEFamilia();
    }

    private void atualizarEstadoEcraInteiro() {
        int verde = ContextCompat.getColor(this, R.color.vital_green);
        int vermelho = ContextCompat.getColor(this, R.color.vital_red);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            tvEstadoEcraInteiro.setText("Ativado");
            tvEstadoEcraInteiro.setTextColor(verde);
            btnAtivarEcraInteiro.setVisibility(View.GONE);
            return;
        }

        boolean ativo = NotificacoesToma.podeUsarEcraInteiro(this);
        if (ativo) {
            tvEstadoEcraInteiro.setText("Ativado");
            tvEstadoEcraInteiro.setTextColor(verde);
            btnAtivarEcraInteiro.setVisibility(View.GONE);
        } else {
            tvEstadoEcraInteiro.setText("Desativado");
            tvEstadoEcraInteiro.setTextColor(vermelho);
            btnAtivarEcraInteiro.setVisibility(View.VISIBLE);
        }
    }

    private void atualizarEstadoNotificacoes() {
        int verde = ContextCompat.getColor(this, R.color.vital_green);
        int vermelho = ContextCompat.getColor(this, R.color.vital_red);

        boolean ativas = NotificationManagerCompat.from(this).areNotificationsEnabled();
        if (ativas && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ativas = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }

        if (ativas) {
            tvEstadoNotificacoes.setText("Ativadas");
            tvEstadoNotificacoes.setTextColor(verde);
            btnAtivarNotificacoes.setVisibility(View.GONE);
        } else {
            tvEstadoNotificacoes.setText("Desativadas");
            tvEstadoNotificacoes.setTextColor(vermelho);
            btnAtivarNotificacoes.setVisibility(View.VISIBLE);
        }
    }

    private void atualizarPerfilEFamilia() {
        SessionManager sessao = new SessionManager(this);
        String nome = sessao.getNome();
        String perfil = sessao.getPerfil();
        if (nome == null || nome.trim().isEmpty()) {
            tvPerfilAtual.setText("Perfil: " + perfil);
        } else {
            tvPerfilAtual.setText(nome + " · " + perfil);
        }

        String codigo = sessao.getCodigoFamilia();
        if (codigo != null && !codigo.trim().isEmpty()) {
            tvCodigoFamiliaAtual.setText("Código de família: " + codigo);
        } else {
            tvCodigoFamiliaAtual.setText("Código de família: Não definido");
        }
    }

    private void abrirDefinicoesEcraInteiro() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir as definições.", Toast.LENGTH_SHORT).show();
        }
    }

    private void abrirDefinicoesNotificacoes() {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir as definições de notificações.", Toast.LENGTH_SHORT).show();
        }
    }
}
