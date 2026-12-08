package pt.ubi.di.pdm.vital;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import pt.ubi.di.pdm.vital.data.model.Horario;
import pt.ubi.di.pdm.vital.data.model.Medicamento;
import pt.ubi.di.pdm.vital.data.model.MedicamentoComHorarios;
import pt.ubi.di.pdm.vital.ui.caixa.CaixaViewModel;
import pt.ubi.di.pdm.vital.util.DataUtil;
import pt.ubi.di.pdm.vital.util.DiasSemana;
import pt.ubi.di.pdm.vital.util.Doses;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;
import pt.ubi.di.pdm.vital.util.FotosUtil;
import pt.ubi.di.pdm.vital.util.SeletorHoraDialog;

/**
 * Formulário de medicamento, usado para criar e para editar.
 *
 * Os horários são uma lista dinâmica de chips: cada um é um minuto do dia,
 * e tocar num remove-o. Os dias da semana saem dos sete interruptores e são
 * convertidos na máscara de bits que a base de dados guarda.
 */
public class AdicionarRemedioActivity extends AppCompatActivity {

    /** Chave do Intent com o id do medicamento a editar; ausente significa novo. */
    public static final String EXTRA_MEDICAMENTO_ID = "medicamentoId";

    private static final double PASSO_DOSE = 0.25;

    // Chaves do estado guardado quando o ecra e recriado (rodar o telemovel).
    private static final String ESTADO_QUANTIDADE = "quantidade";
    private static final String ESTADO_MINUTOS = "minutos";
    private static final String ESTADO_CARREGADO = "jaCarregado";
    private static final String ESTADO_FOTO = "fotoUri";
    private static final String ESTADO_FICHEIRO_CAMARA = "ficheiroCamara";

    private CaixaViewModel modelo;

    private long medicamentoId;
    private double quantidade = 1.0;
    private final List<Integer> minutos = new ArrayList<>();

    private LinearLayout chips;
    private TextView tvQuantidade;
    private EditText etNome;
    private ToggleButton[] dias;
    private boolean jaCarregado;
    private Medicamento medicamentoExistente;

    private ImageView ivFotoMed;
    private View tvFotoPlaceholder;
    private MaterialButton btnEscolherFoto;
    private String fotoUriAtual;
    private File ficheiroFotoCamara;

    private final ActivityResultLauncher<Uri> lancarCamara =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), sucesso -> {
                if (Boolean.TRUE.equals(sucesso) && ficheiroFotoCamara != null
                        && FotosUtil.comprimirFicheiro(ficheiroFotoCamara)) {
                    fotoUriAtual = ficheiroFotoCamara.getAbsolutePath();
                    atualizarPreviewFoto();
                } else if (ficheiroFotoCamara != null && ficheiroFotoCamara.exists()) {
                    FotosUtil.apagarFoto(ficheiroFotoCamara.getAbsolutePath());
                }
            });

    private final ActivityResultLauncher<String> lancarGaleria =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) {
                    return;
                }
                String caminho = FotosUtil.copiarDaGaleria(this, uri, "med");
                if (caminho != null) {
                    fotoUriAtual = caminho;
                    atualizarPreviewFoto();
                } else {
                    Toast.makeText(this, "Não foi possível carregar a foto.", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_adicionar_remedio);
        EnquadramentoEcra.aplicar(this);

        modelo = new ViewModelProvider(this).get(CaixaViewModel.class);
        medicamentoId = getIntent().getLongExtra(EXTRA_MEDICAMENTO_ID, 0L);

        etNome = findViewById(R.id.etNomeMed);
        tvQuantidade = findViewById(R.id.tvQuantidadeDose);
        chips = findViewById(R.id.layoutHorariosChips);
        ivFotoMed = findViewById(R.id.ivFotoMedForm);
        tvFotoPlaceholder = findViewById(R.id.tvFotoMedFormPlaceholder);
        btnEscolherFoto = findViewById(R.id.btnEscolherFotoMed);

        View.OnClickListener abrirOpcoesFoto = v -> mostrarDialogoFoto();
        findViewById(R.id.cardFotoMedForm).setOnClickListener(abrirOpcoesFoto);
        btnEscolherFoto.setOnClickListener(abrirOpcoesFoto);
        atualizarPreviewFoto();

        dias = new ToggleButton[]{
                findViewById(R.id.tbSeg), findViewById(R.id.tbTer),
                findViewById(R.id.tbQua), findViewById(R.id.tbQui),
                findViewById(R.id.tbSex), findViewById(R.id.tbSab),
                findViewById(R.id.tbDom)};

        // O chip do layout é só um exemplo de desenho; os reais são criados aqui.
        chips.removeAllViews();

        // ---------- Rodar o ecrã não pode perder o formulário ----------
        // O nome e os dias da semana são views com id e voltam sozinhos. A
        // dose, as horas das tomas e a foto são campos Java: sem isto, rodar o
        // telemóvel apagava as horas que a pessoa acabou de acrescentar.
        //
        // O jaCarregado também vai no Bundle, e é o mais importante: se voltasse
        // a false, o observador de carregarExistente() lia outra vez da base de
        // dados e escrevia por cima das alterações ainda não gravadas.
        if (savedInstanceState != null) {
            quantidade = savedInstanceState.getDouble(ESTADO_QUANTIDADE, quantidade);
            jaCarregado = savedInstanceState.getBoolean(ESTADO_CARREGADO, false);
            fotoUriAtual = savedInstanceState.getString(ESTADO_FOTO);

            String caminhoCamara = savedInstanceState.getString(ESTADO_FICHEIRO_CAMARA);
            ficheiroFotoCamara = caminhoCamara == null ? null : new File(caminhoCamara);

            int[] horas = savedInstanceState.getIntArray(ESTADO_MINUTOS);
            if (horas != null) {
                minutos.clear();
                for (int valor : horas) {
                    minutos.add(valor);
                }
            }
            atualizarPreviewFoto();
            desenharChips();
        }

        mostrarQuantidade();

        findViewById(R.id.btnMenosDose).setOnClickListener(v -> {
            if (quantidade > PASSO_DOSE) {
                quantidade = Math.round((quantidade - PASSO_DOSE) * 100.0) / 100.0;
                mostrarQuantidade();
            }
        });

        findViewById(R.id.btnMaisDose).setOnClickListener(v -> {
            quantidade = Math.round((quantidade + PASSO_DOSE) * 100.0) / 100.0;
            mostrarQuantidade();
        });

        findViewById(R.id.btnAdicionarHora).setOnClickListener(v -> escolherHora());
        findViewById(R.id.btnVoltarNovo).setOnClickListener(v -> finish());
        findViewById(R.id.btnGuardarMed).setOnClickListener(v -> guardar());

        View btnSuspender = findViewById(R.id.btnSuspenderMed);
        if (medicamentoId != 0) {
            btnSuspender.setVisibility(View.VISIBLE);
            btnSuspender.setOnClickListener(v -> confirmarSuspensao());
            carregarExistente();
        } else if (savedInstanceState == null) {
            // Um medicamento novo começa com uma hora sugerida, para o ecrã
            // não ficar vazio e sem indicação do que fazer. Só na primeira vez:
            // depois de rodar, as horas vêm do Bundle e esta voltaria a entrar.
            minutos.add(8 * 60);
            desenharChips();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putDouble(ESTADO_QUANTIDADE, quantidade);
        estado.putBoolean(ESTADO_CARREGADO, jaCarregado);
        estado.putString(ESTADO_FOTO, fotoUriAtual);
        estado.putString(ESTADO_FICHEIRO_CAMARA,
                ficheiroFotoCamara == null ? null : ficheiroFotoCamara.getAbsolutePath());

        int[] horas = new int[minutos.size()];
        for (int i = 0; i < horas.length; i++) {
            horas[i] = minutos.get(i);
        }
        estado.putIntArray(ESTADO_MINUTOS, horas);
    }

    /** Edição: preenche o formulário com o que está na base de dados, uma só vez. */
    private void carregarExistente() {
        modelo.observarUm(medicamentoId).observe(this, item -> {
            if (item == null || item.medicamento == null || jaCarregado) {
                return;
            }
            jaCarregado = true;
            medicamentoExistente = item.medicamento;

            Medicamento med = item.medicamento;
            String dosagem = med.getDosagem();
            etNome.setText(dosagem == null || dosagem.trim().isEmpty()
                    ? med.getNome() : med.getNome() + " " + dosagem);

            quantidade = Math.max(PASSO_DOSE, med.getQuantidadePorToma());
            mostrarQuantidade();

            fotoUriAtual = med.getFotoUri();
            atualizarPreviewFoto();

            minutos.clear();
            if (item.horarios != null) {
                for (Horario horario : item.horarios) {
                    minutos.add(horario.getMinutosDoDia());
                }
            }
            desenharChips();

            for (int i = 0; i < dias.length; i++) {
                dias[i].setChecked((med.getDiasSemana() & (1 << i)) != 0);
            }
        });
    }

    private void mostrarQuantidade() {
        tvQuantidade.setText(Doses.formatarQuantidade(quantidade));
    }

    private void escolherHora() {
        SeletorHoraDialog.mostrar(
                this, "Escolher hora da toma", 8, 0, "Adicionar", (hora, minuto) -> {
                    int valor = hora * 60 + minuto;
                    if (minutos.contains(valor)) {
                        Toast.makeText(this, "Essa hora já está na lista.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    minutos.add(valor);
                    desenharChips();
                });
    }

    /** Recria os chips a partir da lista, sempre ordenados por hora. */
    private void desenharChips() {
        Collections.sort(minutos);
        chips.removeAllViews();

        for (Integer valor : new ArrayList<>(minutos)) {
            MaterialButton chip = new MaterialButton(this);
            chip.setText(DataUtil.formatarMinutos(valor) + "  ×");
            chip.setTextSize(20f);
            chip.setAllCaps(false);
            chip.setMinHeight((int) (60 * getResources().getDisplayMetrics().density));
            chip.setInsetTop(0);
            chip.setInsetBottom(0);
            chip.setCornerRadius((int) (12 * getResources().getDisplayMetrics().density));
            chip.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(this, R.color.vital_green)));
            chip.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.white));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd((int) (8 * getResources().getDisplayMetrics().density));
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> {
                minutos.remove(valor);
                desenharChips();
            });

            chips.addView(chip);
        }
    }

    private void guardar() {
        String nome = etNome.getText().toString().trim();
        if (nome.isEmpty()) {
            etNome.setError("Indique o nome do medicamento");
            etNome.requestFocus();
            return;
        }
        if (minutos.isEmpty()) {
            Toast.makeText(this, "Acrescente pelo menos uma hora.", Toast.LENGTH_LONG).show();
            return;
        }

        int mascara = 0;
        for (int i = 0; i < dias.length; i++) {
            if (dias[i].isChecked()) {
                mascara |= (1 << i);
            }
        }
        if (mascara == 0) {
            Toast.makeText(this, "Escolha pelo menos um dia da semana.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        Medicamento med = medicamentoExistente != null ? medicamentoExistente : new Medicamento();
        med.setId(medicamentoId);
        separarNomeEDosagem(med, nome);
        med.setQuantidadePorToma(quantidade);
        med.setFotoUri(fotoUriAtual);
        med.setDiasSemana(mascara);
        med.setAtivo(true);

        modelo.guardar(med, new ArrayList<>(minutos));
        Toast.makeText(this, "Medicamento guardado.", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void mostrarDialogoFoto() {
        List<String> opcoes = new ArrayList<>();
        opcoes.add("Tirar foto");
        opcoes.add("Escolher da galeria");
        if (fotoUriAtual != null && !fotoUriAtual.trim().isEmpty()) {
            opcoes.add("Remover foto");
        }

        new AlertDialog.Builder(this)
                .setTitle("Foto do medicamento")
                .setItems(opcoes.toArray(new String[0]), (d, qual) -> {
                    if (qual == 0) {
                        ficheiroFotoCamara = FotosUtil.criarFicheiroFoto(this, "med");
                        Uri uri = FotosUtil.uriParaFicheiro(this, ficheiroFotoCamara);
                        lancarCamara.launch(uri);
                    } else if (qual == 1) {
                        lancarGaleria.launch("image/*");
                    } else if (qual == 2) {
                        fotoUriAtual = null;
                        atualizarPreviewFoto();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void atualizarPreviewFoto() {
        FotosUtil.mostrarFotoOuPlaceholder(ivFotoMed, tvFotoPlaceholder, fotoUriAtual);
        boolean temFoto = ivFotoMed != null && ivFotoMed.getVisibility() == View.VISIBLE;
        if (btnEscolherFoto != null) {
            btnEscolherFoto.setText(temFoto ? "Alterar foto" : "Adicionar foto");
        }
    }

    private void confirmarSuspensao() {
        new AlertDialog.Builder(this)
                .setTitle("Suspender medicamento")
                .setMessage("Deixar de receber alarmes para este medicamento? O historial já registado será mantido.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Suspender", (d, w) -> {
                    modelo.suspender(medicamentoId);
                    Toast.makeText(this, "Medicamento suspenso.", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .show();
    }

    /**
     * O campo é único ("Metformina 500 mg") mas a base de dados guarda o nome
     * e a dosagem em colunas separadas, para poder procurar por nome sem
     * apanhar a dosagem pelo meio. A última palavra com um número passa a
     * dosagem; o resto é o nome.
     */
    private void separarNomeEDosagem(Medicamento med, String texto) {
        int corte = -1;
        for (int i = 0; i < texto.length(); i++) {
            if (Character.isDigit(texto.charAt(i))) {
                corte = i;
                break;
            }
        }
        if (corte > 0) {
            med.setNome(texto.substring(0, corte).trim());
            med.setDosagem(texto.substring(corte).trim());
        } else {
            med.setNome(texto);
            med.setDosagem(null);
        }
    }

    /** Converte um dia do calendário no índice usado pelos sete interruptores. */
    @SuppressWarnings("unused")
    private int indiceDe(DayOfWeek dia) {
        return DiasSemana.mascaraDe(dia);
    }
}
