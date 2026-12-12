package pt.ubi.di.pdm.vital;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.PapelMembro;
import pt.ubi.di.pdm.vital.ui.comunidade.ComunidadeViewModel;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;
import pt.ubi.di.pdm.vital.util.FotosUtil;

/**
 * Comunidade: o centro da rede de apoio.
 *
 * Mostra o cartão de identificação com relação (ex.: "Carlos a cuidar de Maria Silva"),
 * breve descrição do perfil (Idoso ou Cuidador) e código da família, os membros da rede
 * e os atalhos para Historial, Consultas, Chat, Ajuda e Saúde.
 */
public class ComunidadeActivity extends AppCompatActivity {

    private static final PapelMembro[] PAPEIS_REDE = {
            PapelMembro.FILHA,
            PapelMembro.FILHO,
            PapelMembro.NETA,
            PapelMembro.NETO,
            PapelMembro.TERAPEUTA,
            PapelMembro.CUIDADOR,
            PapelMembro.OUTRO
    };

    private ComunidadeViewModel modelo;
    private SessionManager sessao;
    private boolean modoCuidador;
    private Membro idosoAtual;
    private Membro cuidadorAtual;

    private TextView tvRelacao;
    private TextView tvNomePrincipal;
    private TextView tvDescricaoPerfil;
    private TextView tvResumoSecundario;
    private TextView tvCodigoFamilia;
    private ImageView ivFotoPerfil;
    private View tvFotoPerfil;

    /** Chave do caminho da foto da câmara, para não ficar órfã ao rodar o ecrã. */
    private static final String ESTADO_FICHEIRO_CAMARA = "ficheiroCamara";

    private File ficheiroFotoCamara;

    private final ActivityResultLauncher<Uri> lancarCamara =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), sucesso -> {
                File ficheiro = ficheiroFotoCamara;
                if (Boolean.TRUE.equals(sucesso) && ficheiro != null) {
                    FotosUtil.comprimirFicheiroAsync(ficheiro, ok -> {
                        if (Boolean.TRUE.equals(ok)) {
                            modelo.atualizarFotoPerfil(modoCuidador, ficheiro.getAbsolutePath());
                        } else {
                            FotosUtil.apagarFotoAsync(ficheiro.getAbsolutePath());
                        }
                    });
                } else if (ficheiro != null) {
                    FotosUtil.apagarFotoAsync(ficheiro.getAbsolutePath());
                }
            });

    private final ActivityResultLauncher<String> lancarGaleria =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) {
                    return;
                }
                FotosUtil.copiarDaGaleriaAsync(this, uri, modoCuidador ? "cuidador" : "idoso",
                        caminho -> {
                            if (caminho != null) {
                                modelo.atualizarFotoPerfil(modoCuidador, caminho);
                            } else if (!isFinishing()) {
                                Toast.makeText(this, "Não foi possível carregar a foto.",
                                        Toast.LENGTH_SHORT).show();
                            }
                        });
            });

    @Override
    protected void onSaveInstanceState(@NonNull Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putString(ESTADO_FICHEIRO_CAMARA,
                ficheiroFotoCamara == null ? null : ficheiroFotoCamara.getAbsolutePath());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_comunidade);
        EnquadramentoEcra.aplicar(this);

        if (savedInstanceState != null) {
            String caminhoCamara = savedInstanceState.getString(ESTADO_FICHEIRO_CAMARA);
            ficheiroFotoCamara = caminhoCamara == null ? null : new File(caminhoCamara);
        }

        sessao = new SessionManager(this);
        modoCuidador = !sessao.isIdoso();
        modelo = new ViewModelProvider(this).get(ComunidadeViewModel.class);

        tvRelacao = findViewById(R.id.tvRelacaoComunidade);
        tvNomePrincipal = findViewById(R.id.tvNomeIdoso);
        tvDescricaoPerfil = findViewById(R.id.tvDescricaoPerfilComunidade);
        tvResumoSecundario = findViewById(R.id.tvResumoSecundarioComunidade);
        tvCodigoFamilia = findViewById(R.id.tvCodigoFamiliaComunidade);
        ivFotoPerfil = findViewById(R.id.ivFotoIdoso);
        tvFotoPerfil = findViewById(R.id.tvFotoIdoso);

        TextView tvTituloMembros = findViewById(R.id.tvTituloMembrosComunidade);
        LinearLayout llChipsMembros = findViewById(R.id.llChipsMembros);
        View btnConvidar = findViewById(R.id.btnConvidarMembro);
        MaterialCardView cardChat = findViewById(R.id.cardChat);
        TextView tvMensagensNovas = findViewById(R.id.tvMensagensNovas);
        TextView tvBadgeChat = findViewById(R.id.tvBadgeChat);
        TextView tvResumoConsultas = findViewById(R.id.tvResumoConsultas);
        TextView tvResumoSaude = findViewById(R.id.tvResumoSaude);

        if (!modoCuidador) {
            tvTituloMembros.setText("Rede de apoio:");
            btnConvidar.setVisibility(View.GONE);
        }

        modelo.getIdoso().observe(this, idoso -> {
            idosoAtual = idoso;
            atualizarCartaoIdentificacao();
        });

        modelo.getCuidador().observe(this, cuidador -> {
            cuidadorAtual = cuidador;
            atualizarCartaoIdentificacao();
        });

        modelo.getRede().observe(this, membros -> desenharChipsMembros(llChipsMembros, membros));

        modelo.getMensagensPorLer().observe(this, porLer -> {
            int n = porLer == null ? 0 : porLer;
            int verde = ContextCompat.getColor(this, R.color.vital_green);
            int vermelho = ContextCompat.getColor(this, R.color.vital_red);
            int navy = ContextCompat.getColor(this, R.color.vital_navy);

            if (n > 0) {
                tvMensagensNovas.setText(n == 1 ? "1 mensagem nova" : n + " mensagens novas");
                tvMensagensNovas.setTextColor(vermelho);
                tvBadgeChat.setText(String.valueOf(n));
                tvBadgeChat.setVisibility(View.VISIBLE);
                cardChat.setStrokeColor(vermelho);
            } else {
                tvMensagensNovas.setText("Sem mensagens novas");
                tvMensagensNovas.setTextColor(verde);
                tvBadgeChat.setVisibility(View.GONE);
                cardChat.setStrokeColor(navy);
            }
        });

        modelo.getConsultasFuturas().observe(this, futuras -> {
            int n = futuras == null ? 0 : futuras;
            tvResumoConsultas.setText(n == 0
                    ? "Nenhuma marcada"
                    : n + (n == 1 ? " próxima" : " próximas"));
        });

        modelo.getUltimoBatimento().observe(this, batimento ->
                tvResumoSaude.setText(batimento == null
                        ? "Sem registos"
                        : Math.round(batimento.getValor()) + " bpm · última medição"));

        findViewById(R.id.cardFotoIdoso).setOnClickListener(v -> mostrarDialogoFotoPerfil());
        findViewById(R.id.layoutInfoIdoso).setOnClickListener(v -> {
            if (modoCuidador) {
                mostrarDialogoEditarIdentificacao();
            } else {
                mostrarDialogoEditarPerfilIdoso();
            }
        });

        if (modoCuidador) {
            tvCodigoFamilia.setOnClickListener(v -> mostrarDialogoCodigoFamilia());
            btnConvidar.setOnClickListener(v -> mostrarOpcoesConvidar());
        }

        findViewById(R.id.btnVoltarComunidade).setOnClickListener(v -> finish());

        abrir(R.id.cardHistorial, HistorialActivity.class);
        abrir(R.id.cardConsultas, ConsultasActivity.class);
        abrir(R.id.cardChat, ChatFamiliaActivity.class);
        abrir(R.id.cardDuvidas, DuvidasActivity.class);
        abrir(R.id.cardSaude, MetricasActivity.class);

        atualizarCartaoIdentificacao();
    }

    @Override
    protected void onResume() {
        super.onResume();
        modelo.atualizarSessao();
        atualizarCartaoIdentificacao();
    }

    private void abrir(int idDoCartao, Class<?> destino) {
        View cartao = findViewById(idDoCartao);
        if (cartao != null) {
            cartao.setOnClickListener(v -> startActivity(new Intent(this, destino)));
        }
    }

    // ---------- Cartão de Identificação (Idoso e Cuidador) ----------

    private Membro membroFotoAtual() {
        return modoCuidador ? cuidadorAtual : idosoAtual;
    }

    private String nomeIdosoEfetivo() {
        if (idosoAtual != null && idosoAtual.getNome() != null && !idosoAtual.getNome().trim().isEmpty()) {
            return idosoAtual.getNome().trim();
        }
        String guardado = sessao.getNomeIdoso();
        return (guardado != null && !guardado.trim().isEmpty()) ? guardado.trim() : "Sem idoso registado";
    }

    private String nomeCuidadorEfetivo() {
        if (cuidadorAtual != null && cuidadorAtual.getNome() != null && !cuidadorAtual.getNome().trim().isEmpty()) {
            return cuidadorAtual.getNome().trim();
        }
        String guardado = sessao.getNomeCuidador();
        if (guardado != null && !guardado.trim().isEmpty()) {
            return guardado.trim();
        }
        if (modoCuidador && sessao.getNome() != null && !sessao.getNome().trim().isEmpty()) {
            return sessao.getNome().trim();
        }
        return null;
    }

    private String descricaoIdosoEfetiva() {
        if (idosoAtual != null && idosoAtual.getDescricao() != null && !idosoAtual.getDescricao().trim().isEmpty()) {
            return idosoAtual.getDescricao().trim();
        }
        String guardada = sessao.getDescricaoIdoso();
        return (guardada != null && !guardada.trim().isEmpty()) ? guardada.trim() : null;
    }

    private String descricaoCuidadorEfetiva() {
        if (cuidadorAtual != null && cuidadorAtual.getDescricao() != null && !cuidadorAtual.getDescricao().trim().isEmpty()) {
            return cuidadorAtual.getDescricao().trim();
        }
        String guardada = sessao.getDescricaoCuidador();
        return (guardada != null && !guardada.trim().isEmpty()) ? guardada.trim() : null;
    }

    private void atualizarCartaoIdentificacao() {
        String nomeIdoso = nomeIdosoEfetivo();
        String nomeCuidador = nomeCuidadorEfetivo();
        String descIdoso = descricaoIdosoEfetiva();
        String descCuidador = descricaoCuidadorEfetiva();

        String relacao = (nomeCuidador != null && !nomeCuidador.isEmpty())
                ? nomeCuidador + " a cuidar de " + nomeIdoso
                : "A cuidar de " + nomeIdoso;

        if (modoCuidador) {
            tvRelacao.setText(relacao + "  ·  Editar");
            tvNomePrincipal.setText(nomeCuidador != null ? nomeCuidador : "Cuidador");
            tvDescricaoPerfil.setText(descCuidador != null
                    ? descCuidador
                    : "Toque para adicionar uma breve descrição do cuidador");

            String resumoIdoso = "Idoso: " + nomeIdoso;
            if (descIdoso != null) {
                resumoIdoso += " · " + descIdoso;
            }
            tvResumoSecundario.setText(resumoIdoso);
            tvResumoSecundario.setVisibility(View.VISIBLE);

            String foto = cuidadorAtual != null ? cuidadorAtual.getFotoUri() : null;
            FotosUtil.mostrarFotoOuPlaceholder(ivFotoPerfil, tvFotoPerfil, foto);
        } else {
            tvRelacao.setText(relacao + "  ·  Editar");
            tvNomePrincipal.setText(nomeIdoso);
            tvDescricaoPerfil.setText(descIdoso != null
                    ? descIdoso
                    : "Toque para adicionar uma breve descrição");
            tvResumoSecundario.setVisibility(View.GONE);

            FotosUtil.mostrarFotoOuPlaceholder(
                    ivFotoPerfil, tvFotoPerfil, idosoAtual == null ? null : idosoAtual.getFotoUri());
        }

        if (sessao.temFamilia()) {
            tvCodigoFamilia.setText("Família: " + sessao.getEtiquetaFamilia());
        } else {
            tvCodigoFamilia.setText(modoCuidador
                    ? "Código da família: Não definido (toque para configurar)"
                    : "Código da família: Não definido");
        }
    }

    private void mostrarDialogoFotoPerfil() {
        Membro alvo = membroFotoAtual();
        String fotoAtual = alvo == null ? null : alvo.getFotoUri();
        String nomeAlvo;
        if (alvo != null && alvo.getNome() != null && !alvo.getNome().trim().isEmpty()) {
            nomeAlvo = alvo.getNome().trim();
        } else if (modoCuidador) {
            String nc = nomeCuidadorEfetivo();
            nomeAlvo = nc != null ? nc : "Cuidador";
        } else {
            nomeAlvo = nomeIdosoEfetivo();
        }

        List<String> opcoes = new ArrayList<>();
        opcoes.add("Tirar foto");
        opcoes.add("Escolher da galeria");
        if (fotoAtual != null && !fotoAtual.trim().isEmpty()) {
            opcoes.add("Remover foto");
        }

        new AlertDialog.Builder(this)
                .setTitle("Foto de " + nomeAlvo)
                .setItems(opcoes.toArray(new String[0]), (d, qual) -> {
                    if (qual == 0) {
                        ficheiroFotoCamara = FotosUtil.criarFicheiroFoto(
                                this, modoCuidador ? "cuidador" : "idoso");
                        Uri uri = FotosUtil.uriParaFicheiro(this, ficheiroFotoCamara);
                        try {
                            lancarCamara.launch(uri);
                        } catch (ActivityNotFoundException e) {
                            FotosUtil.apagarFotoAsync(ficheiroFotoCamara.getAbsolutePath());
                            Toast.makeText(this, "Câmara não disponível neste telemóvel.",
                                    Toast.LENGTH_SHORT).show();
                        }
                    } else if (qual == 1) {
                        try {
                            lancarGaleria.launch("image/*");
                        } catch (ActivityNotFoundException e) {
                            Toast.makeText(this, "Galeria não disponível neste telemóvel.",
                                    Toast.LENGTH_SHORT).show();
                        }
                    } else if (qual == 2) {
                        modelo.atualizarFotoPerfil(modoCuidador, null);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void mostrarDialogoEditarPerfilIdoso() {
        int pad = dp(20);
        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(12), pad, dp(4));
        scroll.addView(container);

        container.addView(criarEtiqueta("O meu nome"));
        String nomeIdoso = (idosoAtual != null && idosoAtual.getNome() != null)
                ? idosoAtual.getNome() : sessao.getNomeIdoso();
        EditText etNomeIdoso = criarCampo("Ex.: Maria Silva",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                nomeIdoso);
        container.addView(etNomeIdoso);

        container.addView(criarEtiqueta("Breve descrição"));
        EditText etDescIdoso = criarCampo("Ex.: Prefere tomar os remédios às refeições",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                descricaoIdosoEfetiva());
        etDescIdoso.setMaxLines(3);
        container.addView(etDescIdoso);

        new AlertDialog.Builder(this)
                .setTitle("Editar o meu perfil")
                .setView(scroll)
                .setNeutralButton("Alterar foto", (d, w) -> mostrarDialogoFotoPerfil())
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (d, w) -> {
                    String novoNomeIdoso = etNomeIdoso.getText().toString().trim();
                    if (novoNomeIdoso.isEmpty()) {
                        Toast.makeText(this, "Indique o seu nome.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String novaDescIdoso = etDescIdoso.getText().toString().trim();
                    modelo.atualizarPerfisIdentificacao(novoNomeIdoso, novaDescIdoso, null, null);
                    Toast.makeText(this, "Perfil atualizado.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void mostrarDialogoEditarIdentificacao() {
        int pad = dp(20);
        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(12), pad, dp(4));
        scroll.addView(container);

        // --- Cuidador ---
        container.addView(criarEtiqueta("Nome do cuidador"));
        EditText etNomeCuidador = criarCampo("Ex.: Carlos",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                nomeCuidadorEfetivo());
        container.addView(etNomeCuidador);

        container.addView(criarEtiqueta("Breve descrição do cuidador"));
        EditText etDescCuidador = criarCampo("Ex.: Filho · Cuidador principal",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                descricaoCuidadorEfetiva());
        etDescCuidador.setMaxLines(3);
        container.addView(etDescCuidador);

        // --- Idoso ---
        container.addView(criarEtiqueta("Nome do idoso"));
        String nomeIdoso = (idosoAtual != null && idosoAtual.getNome() != null)
                ? idosoAtual.getNome() : sessao.getNomeIdoso();
        EditText etNomeIdoso = criarCampo("Ex.: Maria Silva",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                nomeIdoso);
        container.addView(etNomeIdoso);

        container.addView(criarEtiqueta("Breve descrição do idoso"));
        EditText etDescIdoso = criarCampo("Ex.: Prefere tomar os remédios às refeições",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                descricaoIdosoEfetiva());
        etDescIdoso.setMaxLines(3);
        container.addView(etDescIdoso);

        new AlertDialog.Builder(this)
                .setTitle("Editar identificação")
                .setView(scroll)
                .setNeutralButton("Alterar foto", (d, w) -> mostrarDialogoFotoPerfil())
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (d, w) -> {
                    String novoNomeIdoso = etNomeIdoso.getText().toString().trim();
                    String novoNomeCuidador = etNomeCuidador.getText().toString().trim();
                    if (novoNomeIdoso.isEmpty() || novoNomeCuidador.isEmpty()) {
                        Toast.makeText(this, "Indique o nome do cuidador e do idoso.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String novaDescIdoso = etDescIdoso.getText().toString().trim();
                    String novaDescCuidador = etDescCuidador.getText().toString().trim();

                    modelo.atualizarPerfisIdentificacao(
                            novoNomeIdoso, novaDescIdoso, novoNomeCuidador, novaDescCuidador);
                    Toast.makeText(this, "Identificação atualizada.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private TextView criarEtiqueta(String texto) {
        TextView tv = new TextView(this);
        tv.setText(texto);
        tv.setTextSize(14f);
        tv.setTextColor(ContextCompat.getColor(this, R.color.vital_gray));
        tv.setPadding(0, dp(10), 0, dp(2));
        return tv;
    }

    private EditText criarCampo(String dica, int inputType, String valorInicial) {
        EditText et = new EditText(this);
        et.setHint(dica);
        et.setInputType(inputType);
        et.setTextSize(17f);
        if (valorInicial != null) {
            et.setText(valorInicial);
            et.setSelection(et.getText().length());
        }
        return et;
    }

    // ---------- Membros dinâmicos da rede ----------

    private void desenharChipsMembros(LinearLayout container, List<Membro> membros) {
        container.removeAllViews();
        if (membros == null || membros.isEmpty()) {
            TextView vazio = new TextView(this);
            vazio.setText("Sem membros na rede ainda");
            vazio.setTextColor(ContextCompat.getColor(this, R.color.vital_gray));
            vazio.setTextSize(15f);
            container.addView(vazio);
            return;
        }

        int padH = dp(14);
        int padV = dp(8);
        int margemFim = dp(8);
        int navy = ContextCompat.getColor(this, R.color.vital_navy);

        for (Membro membro : membros) {
            if (membro.getPapel() == PapelMembro.IDOSO) {
                continue;
            }
            TextView chip = new TextView(this);
            String etiqueta = membro.getPapel() != null
                    ? membro.getNome() + " · " + membro.getPapel().getEtiqueta()
                    : membro.getNome();
            chip.setText(etiqueta);
            chip.setTextColor(navy);
            chip.setTextSize(16f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setBackgroundResource(R.drawable.bg_chip_membro);
            chip.setPadding(padH, padV, padH, padV);
            chip.setMinHeight(dp(44));
            chip.setGravity(android.view.Gravity.CENTER_VERTICAL);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(margemFim);
            chip.setLayoutParams(lp);

            if (modoCuidador) {
                chip.setClickable(true);
                chip.setFocusable(true);
                chip.setOnClickListener(v -> mostrarDialogoMembro(membro));
            }
            container.addView(chip);
        }
    }

    /** Abre formulário para criar (membro == null) ou editar/remover um membro da rede. */
    private void mostrarDialogoMembro(Membro existente) {
        boolean editar = existente != null;
        int pad = dp(20);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(12), pad, 0);

        EditText etNome = new EditText(this);
        etNome.setHint("Nome (ex.: Ana)");
        etNome.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etNome.setTextSize(18f);
        if (editar && existente.getNome() != null) {
            etNome.setText(existente.getNome());
        }
        container.addView(etNome);

        TextView tvLabelPapel = new TextView(this);
        tvLabelPapel.setText("Papel na rede");
        tvLabelPapel.setTextSize(14f);
        tvLabelPapel.setTextColor(ContextCompat.getColor(this, R.color.vital_gray));
        tvLabelPapel.setPadding(0, dp(12), 0, dp(4));
        container.addView(tvLabelPapel);

        List<String> etiquetas = new ArrayList<>();
        int indiceSelecionado = PAPEIS_REDE.length - 1;
        for (int i = 0; i < PAPEIS_REDE.length; i++) {
            etiquetas.add(PAPEIS_REDE[i].getEtiqueta());
            if (editar && existente.getPapel() == PAPEIS_REDE[i]) {
                indiceSelecionado = i;
            }
        }
        if (!editar) {
            indiceSelecionado = 0;
        }
        Spinner spPapel = new Spinner(this);
        ArrayAdapter<String> adapterPapel = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, etiquetas);
        spPapel.setAdapter(adapterPapel);
        spPapel.setSelection(indiceSelecionado);
        container.addView(spPapel);

        EditText etTelefone = new EditText(this);
        etTelefone.setHint("Telefone (opcional)");
        etTelefone.setInputType(InputType.TYPE_CLASS_PHONE);
        etTelefone.setTextSize(18f);
        if (editar && existente.getTelefone() != null) {
            etTelefone.setText(existente.getTelefone());
        }
        LinearLayout.LayoutParams lpTel = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpTel.topMargin = dp(10);
        etTelefone.setLayoutParams(lpTel);
        container.addView(etTelefone);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(editar ? "Editar membro" : "Novo membro da rede")
                .setView(container)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (d, w) -> {
                    String nome = etNome.getText().toString().trim();
                    if (nome.isEmpty()) {
                        Toast.makeText(this, "Indique o nome do membro.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Membro alvo = editar ? existente : new Membro();
                    alvo.setNome(nome);
                    alvo.setPapel(PAPEIS_REDE[spPapel.getSelectedItemPosition()]);
                    String tel = etTelefone.getText().toString().trim();
                    alvo.setTelefone(tel.isEmpty() ? null : tel);
                    if (!editar) {
                        alvo.setPodeVerHistorial(true);
                        alvo.setRecebeAvisos(true);
                    }
                    modelo.guardarMembro(alvo);
                    Toast.makeText(this,
                            editar ? "Membro atualizado." : "Membro adicionado.",
                            Toast.LENGTH_SHORT).show();
                });

        boolean proprioMembro = editar && existente.getId() == sessao.getMembroId();
        if (editar && !proprioMembro) {
            builder.setNeutralButton("Remover", (d, w) -> confirmarRemocaoMembro(existente));
        }

        builder.show();
    }

    private void confirmarRemocaoMembro(Membro membro) {
        new AlertDialog.Builder(this)
                .setTitle("Remover membro")
                .setMessage("Tem a certeza de que quer remover " + membro.getNome()
                        + " da rede de apoio? As mensagens, notas e dúvidas desta pessoa serão apagadas.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Remover", (d, w) -> {
                    FotosUtil.apagarFotoAsync(membro.getFotoUri());
                    modelo.apagarMembro(membro);
                    Toast.makeText(this, "Membro removido.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    // ---------- Botão + Convidar ----------

    private void mostrarOpcoesConvidar() {
        String[] opcoes = {"Adicionar membro à rede", "Código da família"};
        new AlertDialog.Builder(this)
                .setTitle("Convidar para a Comunidade")
                .setItems(opcoes, (d, qual) -> {
                    if (qual == 0) {
                        mostrarDialogoMembro(null);
                    } else {
                        mostrarDialogoCodigoFamilia();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void mostrarDialogoCodigoFamilia() {
        int pad = dp(20);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(12), pad, 0);

        TextView tvInfo = new TextView(this);
        tvInfo.setText("O nome é só para ver no ecrã. O código é o que liga os telemóveis "
                + "ao chat, à ajuda e à identificação da família - é esse que se partilha.");
        tvInfo.setTextColor(ContextCompat.getColor(this, R.color.vital_gray));
        tvInfo.setTextSize(15f);
        container.addView(tvInfo);

        EditText etNomeFamilia = new EditText(this);
        etNomeFamilia.setHint("Nome da família (ex.: Os Silvas)");
        etNomeFamilia.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etNomeFamilia.setTextSize(20f);
        etNomeFamilia.setText(sessao.getNomeFamilia());
        LinearLayout.LayoutParams lpNome = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpNome.topMargin = dp(12);
        etNomeFamilia.setLayoutParams(lpNome);
        container.addView(etNomeFamilia);

        LinearLayout linha = new LinearLayout(this);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        linha.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lpLinha = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpLinha.topMargin = dp(12);
        linha.setLayoutParams(lpLinha);

        EditText etCodigo = new EditText(this);
        etCodigo.setHint("Ex.: K7M9P2");
        etCodigo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        etCodigo.setTextSize(20f);
        if (sessao.temFamilia()) {
            etCodigo.setText(sessao.getCodigoFamilia());
        }
        LinearLayout.LayoutParams lpEdit = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lpEdit.setMarginEnd(dp(8));
        etCodigo.setLayoutParams(lpEdit);

        MaterialButton btnGerar = new MaterialButton(this);
        btnGerar.setText("Gerar");
        btnGerar.setAllCaps(false);
        btnGerar.setOnClickListener(v -> etCodigo.setText(SessionManager.gerarCodigoFamilia()));

        linha.addView(etCodigo);
        linha.addView(btnGerar);
        container.addView(linha);

        new AlertDialog.Builder(this)
                .setTitle("Família")
                .setView(container)
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Partilhar código", (d, w) -> {
                    String codigo = etCodigo.getText().toString().trim().toUpperCase(Locale.ROOT);
                    if (codigo.isEmpty()) {
                        codigo = SessionManager.gerarCodigoFamilia();
                    }
                    sessao.setNomeFamilia(etNomeFamilia.getText().toString());
                    ((VitalApp) getApplication()).getSincronizacao().entrarNaFamilia(codigo);
                    atualizarCartaoIdentificacao();
                    Intent partilha = new Intent(Intent.ACTION_SEND);
                    partilha.setType("text/plain");
                    partilha.putExtra(Intent.EXTRA_TEXT,
                            "Junta-te à nossa família na app Vital+ com o código: " + codigo);
                    startActivity(Intent.createChooser(partilha, "Partilhar código da família"));
                })
                .setPositiveButton("Guardar", (d, w) -> {
                    String codigo = etCodigo.getText().toString().trim().toUpperCase(Locale.ROOT);
                    if (codigo.isEmpty()) {
                        Toast.makeText(this, "Indique ou gere um código.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sessao.setNomeFamilia(etNomeFamilia.getText().toString());
                    ((VitalApp) getApplication()).getSincronizacao().entrarNaFamilia(codigo);
                    atualizarCartaoIdentificacao();
                    Toast.makeText(this, "Ligado à família " + sessao.getEtiquetaFamilia() + ".",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }
}
