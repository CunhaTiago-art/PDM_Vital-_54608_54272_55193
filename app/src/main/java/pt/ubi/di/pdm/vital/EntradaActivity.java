package pt.ubi.di.pdm.vital;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;

public class EntradaActivity extends AppCompatActivity {

    public static final String EXTRA_TROCAR_PERFIL = "trocar_perfil";

    private static final String ESTADO_PERFIL = "perfil";

    private String perfilSelecionado = "Idoso";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SessionManager sessao = new SessionManager(this);
        boolean trocarPerfil = getIntent().getBooleanExtra(EXTRA_TROCAR_PERFIL, false);
        String nomeGuardado = sessao.getNome();

        // Se já houver sessão e não veio do botão "Trocar", entra direto no Dashboard
        if (!trocarPerfil && nomeGuardado != null && !nomeGuardado.trim().isEmpty()) {
            VitalApp app = (VitalApp) getApplication();
            app.getRepositorio().prepararSessao(null);
            if (sessao.temFamilia()) {
                app.getSincronizacao().iniciar();
            }
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_entrada);
        EnquadramentoEcra.aplicar(this);

        MaterialButton btnIdoso = findViewById(R.id.btnPerfilIdoso);
        MaterialButton btnCuidador = findViewById(R.id.btnPerfilCuidador);
        MaterialButton btnMostrarCamposConfig = findViewById(R.id.btnMostrarCamposConfig);
        View layoutCamposConfiguracao = findViewById(R.id.layoutCamposConfiguracao);
        EditText etNome = findViewById(R.id.etNomeUtilizador);
        EditText etCodigo = findViewById(R.id.etCodigoFamilia);
        MaterialButton btnGerarCodigo = findViewById(R.id.btnGerarCodigo);
        MaterialButton btnEntrar = findViewById(R.id.btnEntrarApp);

        View cardContinuar = findViewById(R.id.cardContinuarSessao);
        TextView tvResumoSessao = findViewById(R.id.tvResumoSessao);
        MaterialButton btnContinuar = findViewById(R.id.btnContinuarSessao);

        // ---------- Acesso rápido se já existir sessão guardada ----------
        if (nomeGuardado != null && !nomeGuardado.trim().isEmpty()) {
            String perfilGuardado = sessao.getPerfil();
            cardContinuar.setVisibility(View.VISIBLE);
            tvResumoSessao.setText("Sessão anterior: " + nomeGuardado + " (" + perfilGuardado + ")");
            btnContinuar.setText("Continuar como " + nomeGuardado + " →");

            btnContinuar.setOnClickListener(v -> {
                VitalApp app = (VitalApp) getApplication();
                app.getRepositorio().prepararSessao(null);
                if (sessao.temFamilia()) {
                    app.getSincronizacao().iniciar();
                }
                startActivity(new Intent(this, MainActivity.class));
                finish();
            });

            // Pré-preenche o código da família se já existir
            if (sessao.temFamilia()) {
                etCodigo.setText(sessao.getCodigoFamilia());
            }
        }

        // ---------- Estado inicial (Idoso por defeito: 0 escrita) ----------
        layoutCamposConfiguracao.setVisibility(View.GONE);
        btnMostrarCamposConfig.setVisibility(View.VISIBLE);

        btnMostrarCamposConfig.setOnClickListener(v -> {
            boolean visivel = layoutCamposConfiguracao.getVisibility() == View.VISIBLE;
            layoutCamposConfiguracao.setVisibility(visivel ? View.GONE : View.VISIBLE);
        });

        // ---------- Seleção de perfil com cartão dinâmico ----------
        btnIdoso.setOnClickListener(v -> {
            perfilSelecionado = "Idoso";
            atualizarEstadoBotoes(btnIdoso, btnCuidador, "✓  Idoso", "Cuidador");
            layoutCamposConfiguracao.setVisibility(View.GONE);
            btnMostrarCamposConfig.setVisibility(View.VISIBLE);
        });

        btnCuidador.setOnClickListener(v -> {
            perfilSelecionado = "Cuidador";
            atualizarEstadoBotoes(btnCuidador, btnIdoso, "✓  Cuidador", "Idoso");
            layoutCamposConfiguracao.setVisibility(View.VISIBLE);
            btnMostrarCamposConfig.setVisibility(View.GONE);
        });

        // Rodar o ecrã recria a activity. O perfil escolhido é um campo Java e
        // mexe em três views ao mesmo tempo, por isso repete-se o próprio toque
        // em vez de reconstruir o estado à mão - assim a regra vive num só
        // sitio. "Idoso" é o arranque por omissão e não precisa de nada.
        if (savedInstanceState != null
                && "Cuidador".equals(savedInstanceState.getString(ESTADO_PERFIL))) {
            btnCuidador.performClick();
        }

        // ---------- Gerar código de família em 1 toque ----------
        btnGerarCodigo.setOnClickListener(v -> {
            String novoCodigo = SessionManager.gerarCodigoFamilia();
            etCodigo.setText(novoCodigo);
            Toast.makeText(this,
                    "Código " + novoCodigo + " criado! Partilhe-o com a família.",
                    Toast.LENGTH_LONG).show();
        });

        // ---------- Entrar ----------
        btnEntrar.setOnClickListener(v -> {
            String nome = etNome.getText().toString().trim();
            if (nome.isEmpty()) {
                nome = perfilSelecionado;
            }

            // Se estiver a mudar de utilizador/perfil, limpa a sessão anterior primeiro
            if (nomeGuardado != null && (!nome.equalsIgnoreCase(nomeGuardado)
                    || !perfilSelecionado.equalsIgnoreCase(sessao.getPerfil()))) {
                sessao.terminarSessao();
            }

            sessao.guardarPerfil(nome, perfilSelecionado);

            VitalApp app = (VitalApp) getApplication();
            String codigo = etCodigo.getText().toString().trim();

            app.getRepositorio().prepararSessao(null);

            if (!codigo.isEmpty()) {
                app.getSincronizacao().entrarNaFamilia(codigo);
            }

            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putString(ESTADO_PERFIL, perfilSelecionado);
    }

    private void atualizarEstadoBotoes(MaterialButton ativo, MaterialButton inativo,
                                       String textoAtivo, String textoInativo) {
        int verde = ContextCompat.getColor(this, R.color.vital_green);
        int navy = ContextCompat.getColor(this, R.color.vital_navy);
        int branco = ContextCompat.getColor(this, R.color.white);

        ativo.setBackgroundTintList(ColorStateList.valueOf(verde));
        ativo.setTextColor(branco);
        ativo.setStrokeWidth(0);
        ativo.setText(textoAtivo);

        inativo.setBackgroundTintList(ColorStateList.valueOf(branco));
        inativo.setTextColor(navy);
        inativo.setStrokeColor(ColorStateList.valueOf(navy));
        inativo.setStrokeWidth(4);
        inativo.setText(textoInativo);
    }
}
