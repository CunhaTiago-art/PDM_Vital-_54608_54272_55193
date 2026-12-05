package pt.ubi.di.pdm.vital;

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
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.PapelMembro;
import pt.ubi.di.pdm.vital.ui.comunidade.ComunidadeViewModel;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;
import pt.ubi.di.pdm.vital.util.FotosUtil;

/**
 * Comunidade: o centro da rede de apoio.
 *
 * Mostra de quem se está a cuidar (com foto e nome editáveis), os membros
 * reais da rede (editáveis ao toque), o botão "+ Convidar" (novo membro ou
 * código da família partilhável) e os contadores das secções.
 */
public class ComunidadeActivity extends AppCompatActivity {

    private static final PapelMembro[] PAPEIS_REDE = {
            PapelMembro.FILHA,
            PapelMembro.FILHO,
            PapelMembro.NETO,
            PapelMembro.NETA,
            PapelMembro.ENFERMEIRO,
            PapelMembro.TERAPEUTA_OCUPACIONAL,
            PapelMembro.CUIDADOR
    };

    private ComunidadeViewModel modelo;
    private Membro idosoAtual;
    private File ficheiroFotoCamara;

    private final ActivityResultLauncher<Uri> lancarCamara =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), sucesso -> {
                if (Boolean.TRUE.equals(sucesso) && ficheiroFotoCamara != null
                        && idosoAtual != null
                        && FotosUtil.comprimirFicheiro(ficheiroFotoCamara)) {
                    guardarNovaFotoIdoso(ficheiroFotoCamara.getAbsolutePath());
                } else if (ficheiroFotoCamara != null && ficheiroFotoCamara.exists()) {
                    FotosUtil.apagarFoto(ficheiroFotoCamara.getAbsolutePath());
                }
            });

    private final ActivityResultLauncher<String> lancarGaleria =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null || idosoAtual == null) {
                    return;
                }
                String caminho = FotosUtil.copiarDaGaleria(this, uri, "idoso");
                if (caminho != null) {
                    guardarNovaFotoIdoso(caminho);
                } else {
                    Toast.makeText(this, "Não foi possível carregar a foto.", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_comunidade);
        EnquadramentoEcra.aplicar(this);

        modelo = new ViewModelProvider(this).get(ComunidadeViewModel.class);

        TextView tvNomeIdoso = findViewById(R.id.tvNomeIdoso);
        ImageView ivFotoIdoso = findViewById(R.id.ivFotoIdoso);
        View tvFotoIdoso = findViewById(R.id.tvFotoIdoso);
        LinearLayout llChipsMembros = findViewById(R.id.llChipsMembros);
        TextView tvMensagensNovas = findViewById(R.id.tvMensagensNovas);
        TextView tvResumoConsultas = findViewById(R.id.tvResumoConsultas);
        TextView tvResumoSaude = findViewById(R.id.tvResumoSaude);

        modelo.getIdoso().observe(this, idoso -> {
            idosoAtual = idoso;
            tvNomeIdoso.setText(idoso == null ? "Sem idoso registado" : idoso.getNome());
            FotosUtil.mostrarFotoOuPlaceholder(
                    ivFotoIdoso, tvFotoIdoso, idoso == null ? null : idoso.getFotoUri());
        });

        modelo.getRede().observe(this, membros -> desenharChipsMembros(llChipsMembros, membros));

        modelo.getMensagensPorLer().observe(this, porLer -> {
            int n = porLer == null ? 0 : porLer;
            tvMensagensNovas.setText(n == 0
                    ? "Sem mensagens novas"
                    : n + (n == 1 ? " mensagem nova" : " mensagens novas"));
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

        findViewById(R.id.cardFotoIdoso).setOnClickListener(v -> {
            if (idosoAtual != null) {
                mostrarDialogoFotoIdoso();
            } else {
                Toast.makeText(this, "Defina primeiro o nome do idoso.", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.layoutInfoIdoso).setOnClickListener(v -> mostrarDialogoEditarIdoso());

        findViewById(R.id.btnVoltarComunidade).setOnClickListener(v -> finish());

        abrir(R.id.cardHistorial, HistorialActivity.class);
        abrir(R.id.cardConsultas, ConsultasActivity.class);
        abrir(R.id.cardChat, ChatFamiliaActivity.class);
        abrir(R.id.cardDuvidas, DuvidasActivity.class);
        abrir(R.id.cardSaude, MetricasActivity.class);

        findViewById(R.id.btnConvidarMembro).setOnClickListener(v -> mostrarOpcoesConvidar());
    }

    private void abrir(int idDoCartao, Class<?> destino) {
        View cartao = findViewById(idDoCartao);
        if (cartao != null) {
            cartao.setOnClickListener(v -> startActivity(new Intent(this, destino)));
        }
    }

    // ---------- Foto e Nome do Idoso ----------

    private void mostrarDialogoFotoIdoso() {
        List<String> opcoes = new ArrayList<>();
        opcoes.add("Tirar foto");
        opcoes.add("Escolher da galeria");
        if (idosoAtual.getFotoUri() != null && !idosoAtual.getFotoUri().trim().isEmpty()) {
            opcoes.add("Remover foto");
        }

        new AlertDialog.Builder(this)
                .setTitle("Foto de " + idosoAtual.getNome())
                .setItems(opcoes.toArray(new String[0]), (d, qual) -> {
                    if (qual == 0) {
                        ficheiroFotoCamara = FotosUtil.criarFicheiroFoto(this, "idoso");
                        Uri uri = FotosUtil.uriParaFicheiro(this, ficheiroFotoCamara);
                        lancarCamara.launch(uri);
                    } else if (qual == 1) {
                        lancarGaleria.launch("image/*");
                    } else if (qual == 2) {
                        guardarNovaFotoIdoso(null);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void guardarNovaFotoIdoso(String novoCaminho) {
        if (idosoAtual == null) {
            return;
        }
        String antiga = idosoAtual.getFotoUri();
        idosoAtual.setFotoUri(novoCaminho);
        modelo.guardarMembro(idosoAtual);
        if (antiga != null && !antiga.equals(novoCaminho)) {
            FotosUtil.apagarFoto(antiga);
        }
    }

    private void mostrarDialogoEditarIdoso() {
        int pad = dp(20);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(12), pad, 0);

        EditText etNome = new EditText(this);
        etNome.setHint("Nome do idoso");
        etNome.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etNome.setTextSize(18f);
        if (idosoAtual != null && idosoAtual.getNome() != null) {
            etNome.setText(idosoAtual.getNome());
            etNome.setSelection(etNome.getText().length());
        }
        container.addView(etNome);

        new AlertDialog.Builder(this)
                .setTitle("Editar nome do idoso")
                .setView(container)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (d, w) -> {
                    String nome = etNome.getText().toString().trim();
                    if (nome.isEmpty()) {
                        Toast.makeText(this, "Indique um nome.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Membro alvo = idosoAtual != null ? idosoAtual : new Membro();
                    if (idosoAtual == null) {
                        alvo.setPapel(PapelMembro.IDOSO);
                        alvo.setPodeVerHistorial(true);
                    }
                    alvo.setNome(nome);
                    modelo.guardarMembro(alvo);
                    Toast.makeText(this, "Nome atualizado.", Toast.LENGTH_SHORT).show();
                })
                .show();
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
            chip.setClickable(true);
            chip.setFocusable(true);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(margemFim);
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> mostrarDialogoMembro(membro));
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
        int indiceSelecionado = 0;
        for (int i = 0; i < PAPEIS_REDE.length; i++) {
            etiquetas.add(PAPEIS_REDE[i].getEtiqueta());
            if (editar && existente.getPapel() == PAPEIS_REDE[i]) {
                indiceSelecionado = i;
            }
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

        // Quem está a usar o telemóvel não se pode remover a si próprio: a sessão
        // ficava a apontar para um membro que já não existe e as mensagens que
        // escrevesse a seguir deixavam de ser gravadas, sem qualquer aviso.
        boolean ehOProprio = editar
                && existente.getId() == new SessionManager(this).getMembroId();
        if (editar && !ehOProprio) {
            builder.setNeutralButton("Remover", (d, w) -> confirmarRemocaoMembro(existente));
        }

        builder.show();
    }

    private void confirmarRemocaoMembro(Membro membro) {
        // Apagar um membro apaga em cascata o que ele escreveu (chave estrangeira
        // com CASCADE): é preciso dizê-lo antes, não depois.
        String aviso = "Tem a certeza de que quer remover " + membro.getNome()
                + " da rede de apoio?\n\nAs mensagens do chat, notas e dúvidas escritas por "
                + membro.getNome() + " também serão apagadas deste telemóvel.";
        if (membro.getOrdemEmergencia() > 0) {
            aviso += "\n\nDeixará também de ser contacto de emergência.";
        }
        new AlertDialog.Builder(this)
                .setTitle("Remover membro")
                .setMessage(aviso)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Remover", (d, w) -> {
                    FotosUtil.apagarFoto(membro.getFotoUri());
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
        SessionManager sessao = new SessionManager(this);
        int pad = dp(20);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(12), pad, 0);

        TextView tvInfo = new TextView(this);
        tvInfo.setText("Partilhe este código para ligar outros telemóveis ao chat e dúvidas da família.");
        tvInfo.setTextColor(ContextCompat.getColor(this, R.color.vital_gray));
        tvInfo.setTextSize(15f);
        container.addView(tvInfo);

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
                .setTitle("Código da família")
                .setView(container)
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Partilhar código", (d, w) -> {
                    String codigo = etCodigo.getText().toString().trim().toUpperCase();
                    if (codigo.isEmpty()) {
                        codigo = SessionManager.gerarCodigoFamilia();
                    }
                    ((VitalApp) getApplication()).getSincronizacao().entrarNaFamilia(codigo);
                    Intent partilha = new Intent(Intent.ACTION_SEND);
                    partilha.setType("text/plain");
                    partilha.putExtra(Intent.EXTRA_TEXT,
                            "Junta-te à nossa família na app Vital+ com o código: " + codigo);
                    startActivity(Intent.createChooser(partilha, "Partilhar código da família"));
                })
                .setPositiveButton("Guardar", (d, w) -> {
                    String codigo = etCodigo.getText().toString().trim().toUpperCase();
                    if (codigo.isEmpty()) {
                        Toast.makeText(this, "Indique ou gere um código.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    ((VitalApp) getApplication()).getSincronizacao().entrarNaFamilia(codigo);
                    Toast.makeText(this, "Ligado à família " + codigo + ".", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }
}
