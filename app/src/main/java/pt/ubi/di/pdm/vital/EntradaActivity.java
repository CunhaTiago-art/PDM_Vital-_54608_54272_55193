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
import pt.ubi.di.pdm.vital.data.VitalRepository;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;

public class EntradaActivity extends AppCompatActivity {

    public static final String EXTRA_TROCAR_PERFIL = "trocar_perfil";

    private static final String ESTADO_PERFIL = "perfil";

    private SessionManager sessao;
    private String perfilSelecionado = "Idoso";
    private String nomeIdosoAtual;
    private String nomeCuidadorAtual;

    private View cardContinuar;
    private TextView tvCodigoFamiliaLogin;
    private MaterialButton btnContinuarIdoso;
    private MaterialButton btnContinuarCuidador;
    private EditText etNome;
    private EditText etCodigo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessao = new SessionManager(this);
        boolean trocarPerfil = getIntent().getBooleanExtra(EXTRA_TROCAR_PERFIL, false);
        String nomeGuardado = sessao.getNome();

        // Se já houver sessão e não veio de "Trocar de perfil" (Definições), entra direto no Dashboard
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
        etNome = findViewById(R.id.etNomeUtilizador);
        etCodigo = findViewById(R.id.etCodigoFamilia);
        MaterialButton btnGerarCodigo = findViewById(R.id.btnGerarCodigo);
        MaterialButton btnEntrar = findViewById(R.id.btnEntrarApp);

        cardContinuar = findViewById(R.id.cardContinuarSessao);
        tvCodigoFamiliaLogin = findViewById(R.id.tvCodigoFamiliaLogin);
        btnContinuarIdoso = findViewById(R.id.btnContinuarSessao);
        btnContinuarCuidador = findViewById(R.id.btnContinuarCuidador);

        nomeIdosoAtual = sessao.getNomeIdoso();
        nomeCuidadorAtual = sessao.getNomeCuidador();

        // Observa os nomes mais recentes na base de dados (incluindo atualizações feitas na Comunidade ou Firebase)
        VitalRepository repositorio = ((VitalApp) getApplication()).getRepositorio();
        repositorio.observarIdoso().observe(this, idoso -> {
            if (idoso != null && idoso.getNome() != null && !idoso.getNome().trim().isEmpty()) {
                String novoNome = idoso.getNome().trim();
                if (!novoNome.equals(nomeIdosoAtual)) {
                    nomeIdosoAtual = novoNome;
                    sessao.atualizarNomeIdoso(nomeIdosoAtual);
                    atualizarCartaoPerfisGuardados();
                }
                if ("Idoso".equals(perfilSelecionado) && etNome.getText().toString().trim().isEmpty()) {
                    etNome.setText(nomeIdosoAtual);
                }
            }
        });

        repositorio.observarCuidador().observe(this, cuidador -> {
            if (cuidador != null && cuidador.getNome() != null && !cuidador.getNome().trim().isEmpty()) {
                String novoNome = cuidador.getNome().trim();
                if (!novoNome.equals(nomeCuidadorAtual)) {
                    nomeCuidadorAtual = novoNome;
                    sessao.atualizarNomeCuidador(nomeCuidadorAtual);
                    atualizarCartaoPerfisGuardados();
                }
                if ("Cuidador".equals(perfilSelecionado) && etNome.getText().toString().trim().isEmpty()) {
                    etNome.setText(nomeCuidadorAtual);
                }
            }
        });

        if (sessao.temFamilia()) {
            etCodigo.setText(sessao.getCodigoFamilia());
        }
        atualizarCartaoPerfisGuardados();

        btnContinuarIdoso.setOnClickListener(v -> entrarRapido("Idoso", nomeIdosoAtual));
        btnContinuarCuidador.setOnClickListener(v -> entrarRapido("Cuidador", nomeCuidadorAtual));

        // ---------- Estado inicial (Idoso por defeito: 0 escrita) ----------
        layoutCamposConfiguracao.setVisibility(View.GONE);
        btnMostrarCamposConfig.setVisibility(View.VISIBLE);
        preencherCamposParaPerfil("Idoso");

        btnMostrarCamposConfig.setOnClickListener(v -> {
            boolean visivel = layoutCamposConfiguracao.getVisibility() == View.VISIBLE;
            layoutCamposConfiguracao.setVisibility(visivel ? View.GONE : View.VISIBLE);
        });

        // ---------- Seleção de perfil com pré-preenchimento ----------
        btnIdoso.setOnClickListener(v -> {
            perfilSelecionado = "Idoso";
            atualizarEstadoBotoes(btnIdoso, btnCuidador, "✓  Idoso", "Cuidador");
            layoutCamposConfiguracao.setVisibility(View.GONE);
            btnMostrarCamposConfig.setVisibility(View.VISIBLE);
            preencherCamposParaPerfil("Idoso");
        });

        btnCuidador.setOnClickListener(v -> {
            perfilSelecionado = "Cuidador";
            atualizarEstadoBotoes(btnCuidador, btnIdoso, "✓  Cuidador", "Idoso");
            layoutCamposConfiguracao.setVisibility(View.VISIBLE);
            btnMostrarCamposConfig.setVisibility(View.GONE);
            preencherCamposParaPerfil("Cuidador");
        });

        // Rodar o ecrã recria a activity. O perfil escolhido é um campo Java e
        // mexe em três views ao mesmo tempo, por isso repete-se o próprio toque
        // em vez de reconstruir o estado à mão.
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
                String guardado = "Idoso".equals(perfilSelecionado) ? nomeIdosoAtual : nomeCuidadorAtual;
                nome = (guardado != null && !guardado.trim().isEmpty()) ? guardado : perfilSelecionado;
            }
            String codigo = etCodigo.getText().toString().trim();
            concluirEntrada(nome, perfilSelecionado, codigo);
        });
    }

    private void atualizarCartaoPerfisGuardados() {
        boolean temIdoso = nomeIdosoAtual != null && !nomeIdosoAtual.trim().isEmpty();
        boolean temCuidador = nomeCuidadorAtual != null && !nomeCuidadorAtual.trim().isEmpty();

        if (!temIdoso && !temCuidador) {
            cardContinuar.setVisibility(View.GONE);
            return;
        }

        cardContinuar.setVisibility(View.VISIBLE);
        if (sessao.temFamilia()) {
            tvCodigoFamiliaLogin.setText("Família: " + sessao.getEtiquetaFamilia());
        } else {
            tvCodigoFamiliaLogin.setText("Código da família: Não definido");
        }

        if (temIdoso) {
            btnContinuarIdoso.setVisibility(View.VISIBLE);
            btnContinuarIdoso.setText("Entrar como " + nomeIdosoAtual + " (Idoso) →");
        } else {
            btnContinuarIdoso.setVisibility(View.GONE);
        }

        if (temCuidador) {
            btnContinuarCuidador.setVisibility(View.VISIBLE);
            btnContinuarCuidador.setText("Entrar como " + nomeCuidadorAtual + " (Cuidador) →");
        } else {
            btnContinuarCuidador.setVisibility(View.GONE);
        }
    }

    private void preencherCamposParaPerfil(String perfil) {
        String nomeSugerido = "Idoso".equals(perfil) ? nomeIdosoAtual : nomeCuidadorAtual;
        etNome.setText(nomeSugerido == null ? "" : nomeSugerido);
        if (sessao.temFamilia()) {
            etCodigo.setText(sessao.getCodigoFamilia());
        }
    }

    private void entrarRapido(String perfil, String nome) {
        String nomeFinal = (nome == null || nome.trim().isEmpty()) ? perfil : nome.trim();
        String codigo = sessao.temFamilia() ? sessao.getCodigoFamilia() : etCodigo.getText().toString().trim();
        concluirEntrada(nomeFinal, perfil, codigo);
    }

    private void concluirEntrada(String nome, String perfil, String codigo) {
        String nomeAnterior = sessao.getNome();
        if (nomeAnterior != null && (!nome.equalsIgnoreCase(nomeAnterior)
                || !perfil.equalsIgnoreCase(sessao.getPerfil()))) {
            sessao.terminarSessao();
        }

        sessao.guardarPerfil(nome, perfil);

        VitalApp app = (VitalApp) getApplication();
        app.getRepositorio().prepararSessao(id -> {
            if (sessao.temFamilia()) {
                app.getSincronizacao().publicarPerfilFamilia();
            }
        });

        if (codigo != null && !codigo.trim().isEmpty()) {
            app.getSincronizacao().entrarNaFamilia(codigo.trim());
        } else if (sessao.temFamilia()) {
            app.getSincronizacao().iniciar();
        }

        startActivity(new Intent(this, MainActivity.class));
        finish();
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
