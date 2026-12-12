package pt.ubi.di.pdm.vital;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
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

import pt.ubi.di.pdm.vital.alarmes.AgendadorAlarmes;
import pt.ubi.di.pdm.vital.alarmes.AgendadorChat;
import pt.ubi.di.pdm.vital.alarmes.NotificacoesToma;
import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;

/**
 * Ecrã de Definições: permite ativar e desativar alertas (alarme no ecrã bloqueado
 * e notificações) diretamente na app, abrindo as definições do Android se faltar
 * permissão do sistema, e consultar/trocar o perfil e família.
 */
public class DefinicoesActivity extends AppCompatActivity {

    private SessionManager sessao;
    private TextView tvEstadoEcraInteiro;
    private TextView tvAvisoEcraInteiro;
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

        sessao = new SessionManager(this);
        tvEstadoEcraInteiro = findViewById(R.id.tvEstadoEcraInteiro);
        tvAvisoEcraInteiro = findViewById(R.id.tvAvisoEcraInteiro);
        btnAtivarEcraInteiro = findViewById(R.id.btnAtivarEcraInteiro);
        tvEstadoNotificacoes = findViewById(R.id.tvEstadoNotificacoes);
        btnAtivarNotificacoes = findViewById(R.id.btnAtivarNotificacoes);
        tvPerfilAtual = findViewById(R.id.tvPerfilAtual);
        tvCodigoFamiliaAtual = findViewById(R.id.tvCodigoFamiliaAtual);

        findViewById(R.id.btnVoltarDefinicoes).setOnClickListener(v -> finish());

        btnAtivarEcraInteiro.setOnClickListener(v -> alternarEcraInteiro());
        btnAtivarNotificacoes.setOnClickListener(v -> alternarNotificacoes());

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
        atualizarEstadoNotificacoes();
        atualizarEstadoEcraInteiro();
        atualizarPerfilEFamilia();
        AgendadorChat.atualizarAgendamento(this);
    }

    private void alternarEcraInteiro() {
        boolean permissaoSistema = NotificacoesToma.podeUsarEcraInteiro(this);
        boolean ativoAgora = NotificacoesToma.ecraInteiroEfetivamenteAtivo(
                sessao.isAlarmeEcraInteiroAtivo(), permissaoSistema);

        if (ativoAgora) {
            sessao.setAlarmeEcraInteiroAtivo(false);
            Toast.makeText(this, "Alarme no ecrã bloqueado desativado.", Toast.LENGTH_SHORT).show();
            atualizarEstadoEcraInteiro();
            return;
        }

        sessao.setAlarmeEcraInteiroAtivo(true);
        if (!permissaoSistema) {
            abrirDefinicoesEcraInteiro();
        } else {
            Toast.makeText(this, "Alarme no ecrã bloqueado ativado.", Toast.LENGTH_SHORT).show();
        }
        atualizarEstadoEcraInteiro();
    }

    private void alternarNotificacoes() {
        boolean permissaoSistema = NotificacoesToma.temPermissaoNotificacoes(this);
        boolean ativasAgora = NotificacoesToma.notificacoesEfetivamenteAtivas(
                sessao.isNotificacoesAtivas(), permissaoSistema);

        if (ativasAgora) {
            sessao.setNotificacoesAtivas(false);
            NotificationManagerCompat.from(this).cancelAll();
            AgendadorAlarmes.reagendar(this);
            AgendadorChat.cancelar(this);
            Toast.makeText(this, "Notificações desativadas.", Toast.LENGTH_SHORT).show();
            atualizarEstadoNotificacoes();
            atualizarEstadoEcraInteiro();
            return;
        }

        sessao.setNotificacoesAtivas(true);
        AgendadorAlarmes.reagendar(this);
        AgendadorChat.atualizarAgendamento(this);
        if (!permissaoSistema) {
            abrirDefinicoesNotificacoes();
        } else {
            Toast.makeText(this, "Notificações ativadas.", Toast.LENGTH_SHORT).show();
        }
        atualizarEstadoNotificacoes();
        atualizarEstadoEcraInteiro();
    }

    private void atualizarEstadoEcraInteiro() {
        int verde = ContextCompat.getColor(this, R.color.vital_green);
        int vermelho = ContextCompat.getColor(this, R.color.vital_red);

        boolean ativo = NotificacoesToma.ecraInteiroEfetivamenteAtivo(
                sessao.isAlarmeEcraInteiroAtivo(), NotificacoesToma.podeUsarEcraInteiro(this));
        boolean notificacoesAtivas = NotificacoesToma.notificacoesEfetivamenteAtivas(
                sessao.isNotificacoesAtivas(), NotificacoesToma.temPermissaoNotificacoes(this));

        if (ativo) {
            tvEstadoEcraInteiro.setText("Ativado");
            tvEstadoEcraInteiro.setTextColor(verde);
        } else {
            tvEstadoEcraInteiro.setText("Desativado");
            tvEstadoEcraInteiro.setTextColor(vermelho);
        }

        tvAvisoEcraInteiro.setVisibility(ativo && !notificacoesAtivas ? View.VISIBLE : View.GONE);
        aplicarEstiloBotaoAlternar(btnAtivarEcraInteiro, ativo, "Ativar", "Desativar");
    }

    private void atualizarEstadoNotificacoes() {
        int verde = ContextCompat.getColor(this, R.color.vital_green);
        int vermelho = ContextCompat.getColor(this, R.color.vital_red);

        boolean ativas = NotificacoesToma.notificacoesEfetivamenteAtivas(
                sessao.isNotificacoesAtivas(), NotificacoesToma.temPermissaoNotificacoes(this));

        if (ativas) {
            tvEstadoNotificacoes.setText("Ativadas");
            tvEstadoNotificacoes.setTextColor(verde);
        } else {
            tvEstadoNotificacoes.setText("Desativadas");
            tvEstadoNotificacoes.setTextColor(vermelho);
        }

        aplicarEstiloBotaoAlternar(btnAtivarNotificacoes, ativas,
                "Ativar notificações", "Desativar notificações");
    }

    private void aplicarEstiloBotaoAlternar(MaterialButton botao, boolean ativo,
                                            String textoAtivar, String textoDesativar) {
        int verde = ContextCompat.getColor(this, R.color.vital_green);
        int vermelho = ContextCompat.getColor(this, R.color.vital_red);
        int branco = ContextCompat.getColor(this, R.color.white);

        botao.setVisibility(View.VISIBLE);
        if (ativo) {
            int larguraContorno = Math.round(2 * getResources().getDisplayMetrics().density);
            botao.setText(textoDesativar);
            botao.setBackgroundTintList(ColorStateList.valueOf(branco));
            botao.setTextColor(vermelho);
            botao.setStrokeWidth(larguraContorno);
            botao.setStrokeColor(ColorStateList.valueOf(vermelho));
            botao.setRippleColor(ColorStateList.valueOf(vermelho).withAlpha(32));
        } else {
            botao.setText(textoAtivar);
            botao.setBackgroundTintList(ColorStateList.valueOf(verde));
            botao.setTextColor(branco);
            botao.setStrokeWidth(0);
            botao.setStrokeColor(ColorStateList.valueOf(Color.TRANSPARENT));
            botao.setRippleColor(ColorStateList.valueOf(branco).withAlpha(48));
        }
    }

    private void atualizarPerfilEFamilia() {
        String nome = sessao.getNome();
        String perfil = sessao.getPerfil();
        if (nome == null || nome.trim().isEmpty()) {
            tvPerfilAtual.setText("Perfil: " + perfil);
        } else {
            tvPerfilAtual.setText(nome + " · " + perfil);
        }

        String codigo = sessao.getCodigoFamilia();
        if (codigo == null || codigo.trim().isEmpty()) {
            tvCodigoFamiliaAtual.setText("Família: Não definida");
        } else if (sessao.getNomeFamilia() == null) {
            tvCodigoFamiliaAtual.setText("Família: " + codigo);
        } else {
            // Com nome dado, o código fica à vista na mesma: é o que se partilha
            // com quem se quer juntar, e as Definições são onde se vai procurá-lo.
            tvCodigoFamiliaAtual.setText("Família: " + sessao.getNomeFamilia()
                    + " (código " + codigo + ")");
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
            abrirDetalhesDaApp("Não foi possível abrir as definições.");
        }
    }

    private void abrirDefinicoesNotificacoes() {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(intent);
        } catch (Exception e) {
            abrirDetalhesDaApp("Não foi possível abrir as definições de notificações.");
        }
    }

    private void abrirDetalhesDaApp(String mensagemErro) {
        try {
            Intent fallback = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(fallback);
        } catch (Exception e) {
            Toast.makeText(this, mensagemErro, Toast.LENGTH_SHORT).show();
        }
    }
}
