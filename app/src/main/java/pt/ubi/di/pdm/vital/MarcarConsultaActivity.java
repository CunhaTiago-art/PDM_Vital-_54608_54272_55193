package pt.ubi.di.pdm.vital;

import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import pt.ubi.di.pdm.vital.data.model.Consulta;
import pt.ubi.di.pdm.vital.data.model.EstadoConsulta;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.PapelMembro;
import pt.ubi.di.pdm.vital.ui.consultas.ConsultasViewModel;
import pt.ubi.di.pdm.vital.util.DataUtil;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;
import pt.ubi.di.pdm.vital.util.SeletorHoraDialog;

/** Formulário "Marcar consulta". Grava na base de dados e volta atrás. */
public class MarcarConsultaActivity extends AppCompatActivity {

    private static final int LEMBRETE_HORA = 60;
    private static final int LEMBRETE_DIA = 1440;
    private static final int LEMBRETE_SEMANA = 10080;

    /** Texto do botao que abre a rede de apoio toda. */
    private static final String ETIQUETA_OUTRO = "Outro\u2026";

    // Chaves do estado guardado quando o ecra e recriado (rodar o telemovel).
    private static final String ESTADO_DATA = "data";
    private static final String ESTADO_HORA = "hora";
    private static final String ESTADO_LEMBRETE = "lembrete";
    private static final String ESTADO_ACOMPANHANTE = "acompanhante";
    private static final String ESTADO_BOTAO = "botaoAcompanhante";
    private static final String ESTADO_ETIQUETA_OUTRO = "etiquetaOutro";
    /** Valor no Bundle para "ninguem escolhido", porque o Bundle nao guarda null. */
    private static final long SEM_ACOMPANHANTE = -1L;

    private ConsultasViewModel modelo;

    private LocalDate dataEscolhida = LocalDate.now().plusDays(1);
    private LocalTime horaEscolhida = LocalTime.of(10, 0);

    private Long acompanhanteId;
    /** Botao que esta marcado, ou null se ainda ninguem foi escolhido. */
    private MaterialButton botaoAcompanhante;
    private int lembreteMinutos = LEMBRETE_DIA;

    private MaterialButton btnFilha;
    private MaterialButton btnNeto;
    private MaterialButton btnEnfermeiro;
    private MaterialButton btnOutro;
    private MaterialButton btn1Hora;
    private MaterialButton btn1Dia;
    private MaterialButton btn1Semana;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_marcar_consulta);
        EnquadramentoEcra.aplicar(this);

        modelo = new ViewModelProvider(this).get(ConsultasViewModel.class);

        EditText etEspecialidade = findViewById(R.id.etEspecialidade);
        EditText etData = findViewById(R.id.etDataConsulta);
        EditText etHora = findViewById(R.id.etHoraConsulta);
        EditText etLocal = findViewById(R.id.etLocalConsulta);

        btnFilha = findViewById(R.id.btnAcompFilha);
        btnNeto = findViewById(R.id.btnAcompNeto);
        btnEnfermeiro = findViewById(R.id.btnAcompEnfermeiro);
        btnOutro = findViewById(R.id.btnAcompOutro);
        btn1Hora = findViewById(R.id.btnLembrete1Hora);
        btn1Dia = findViewById(R.id.btnLembrete1Dia);
        btn1Semana = findViewById(R.id.btnLembrete1Semana);

        // ---------- Rodar o ecrã não pode perder o formulário ----------
        // Ao rodar, o Android destrói e recria a activity. A especialidade e o
        // local são EditText com id e voltam sozinhos; a data, a hora, o
        // acompanhante e o lembrete são campos Java, e sem isto voltavam aos
        // valores de arranque. Restaura-se antes de desenhar, para o que
        // aparece no ecrã nunca discordar do que vai ser gravado.
        if (savedInstanceState != null) {
            dataEscolhida = LocalDate.ofEpochDay(savedInstanceState.getLong(
                    ESTADO_DATA, dataEscolhida.toEpochDay()));
            horaEscolhida = LocalTime.ofSecondOfDay(savedInstanceState.getInt(
                    ESTADO_HORA, horaEscolhida.toSecondOfDay()));
            lembreteMinutos = savedInstanceState.getInt(ESTADO_LEMBRETE, lembreteMinutos);

            long guardado = savedInstanceState.getLong(ESTADO_ACOMPANHANTE, SEM_ACOMPANHANTE);
            acompanhanteId = guardado == SEM_ACOMPANHANTE ? null : guardado;
            botaoAcompanhante = botaoPorId(savedInstanceState.getInt(ESTADO_BOTAO, 0));

            String etiqueta = savedInstanceState.getString(ESTADO_ETIQUETA_OUTRO);
            if (etiqueta != null) {
                btnOutro.setText(etiqueta);
            }
        }

        // ---------- Data e hora com seletores do sistema ----------
        // Os campos não aceitam escrita: evita datas inválidas e é mais fácil
        // para quem tem dificuldade em escrever no teclado.
        etData.setFocusable(false);
        etHora.setFocusable(false);
        mostrarData(etData);
        mostrarHora(etHora);

        etData.setOnClickListener(v -> new DatePickerDialog(this,
                (picker, ano, mes, dia) -> {
                    dataEscolhida = LocalDate.of(ano, mes + 1, dia);
                    mostrarData(etData);
                },
                dataEscolhida.getYear(),
                dataEscolhida.getMonthValue() - 1,
                dataEscolhida.getDayOfMonth()).show());

        etHora.setOnClickListener(v ->
                SeletorHoraDialog.mostrar(
                        this,
                        "Escolher hora da consulta",
                        horaEscolhida.getHour(),
                        horaEscolhida.getMinute(),
                        "Confirmar",
                        (hora, minuto) -> {
                            horaEscolhida = LocalTime.of(hora, minuto);
                            mostrarHora(etHora);
                        }));

        // ---------- Quem acompanha ----------
        // Os botões do wireframe são papéis, não pessoas. Aqui procura-se na
        // rede de apoio quem tem esse papel e guarda-se o id dessa pessoa. Os
        // papéis sem botão próprio (Filho, Neta, Terapeuta ocupacional,
        // Cuidador) chegam-se pelo "Outro…", que abre a rede toda.
        modelo.getRede().observe(this, rede -> {
            btnFilha.setOnClickListener(v -> escolherPorPapel(rede, PapelMembro.FILHA, btnFilha));
            btnNeto.setOnClickListener(v -> escolherPorPapel(rede, PapelMembro.NETO, btnNeto));
            btnEnfermeiro.setOnClickListener(v ->
                    escolherPorPapel(rede, PapelMembro.ENFERMEIRO, btnEnfermeiro));
            btnOutro.setOnClickListener(v -> escolherDaRede(rede));
        });
        // Nenhum acompanhante escolhido ainda: nenhum botão pintado.
        pintarAcompanhantes();

        // ---------- Lembrete ----------
        btn1Hora.setOnClickListener(v -> escolherLembrete(LEMBRETE_HORA));
        btn1Dia.setOnClickListener(v -> escolherLembrete(LEMBRETE_DIA));
        btn1Semana.setOnClickListener(v -> escolherLembrete(LEMBRETE_SEMANA));
        pintarLembretes();

        findViewById(R.id.btnVoltarMarcarConsulta).setOnClickListener(v -> finish());

        findViewById(R.id.btnGuardarConsulta).setOnClickListener(v ->
                guardar(etEspecialidade, etLocal));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putLong(ESTADO_DATA, dataEscolhida.toEpochDay());
        estado.putInt(ESTADO_HORA, horaEscolhida.toSecondOfDay());
        estado.putInt(ESTADO_LEMBRETE, lembreteMinutos);
        estado.putLong(ESTADO_ACOMPANHANTE,
                acompanhanteId == null ? SEM_ACOMPANHANTE : acompanhanteId);
        estado.putInt(ESTADO_BOTAO,
                botaoAcompanhante == null ? 0 : botaoAcompanhante.getId());
        estado.putString(ESTADO_ETIQUETA_OUTRO, btnOutro.getText().toString());
    }

    /** O Bundle guarda o id da view, nao a referência; isto traduz de volta. */
    private MaterialButton botaoPorId(int id) {
        if (id == R.id.btnAcompFilha) {
            return btnFilha;
        }
        if (id == R.id.btnAcompNeto) {
            return btnNeto;
        }
        if (id == R.id.btnAcompEnfermeiro) {
            return btnEnfermeiro;
        }
        if (id == R.id.btnAcompOutro) {
            return btnOutro;
        }
        return null;
    }

    private void guardar(EditText etEspecialidade, EditText etLocal) {
        String especialidade = etEspecialidade.getText().toString().trim();
        if (especialidade.isEmpty()) {
            etEspecialidade.setError("Indique a especialidade ou o motivo");
            etEspecialidade.requestFocus();
            return;
        }

        LocalDateTime quando = LocalDateTime.of(dataEscolhida, horaEscolhida);
        if (quando.isBefore(LocalDateTime.now())) {
            Toast.makeText(this, "Essa data já passou.", Toast.LENGTH_LONG).show();
            return;
        }

        Consulta consulta = new Consulta();
        consulta.setEspecialidade(especialidade);
        consulta.setDataHora(DataUtil.paraMillis(quando));
        consulta.setLocal(etLocal.getText().toString().trim());
        consulta.setAcompanhanteId(acompanhanteId);
        consulta.setLembreteMinutos(lembreteMinutos);
        consulta.setEstado(EstadoConsulta.AGENDADA);

        modelo.guardar(consulta);
        Toast.makeText(this, "Consulta marcada.", Toast.LENGTH_SHORT).show();
        finish();
    }

    /** Botões de papel: procura na rede a primeira pessoa com esse papel. */
    private void escolherPorPapel(List<Membro> rede, PapelMembro papel,
                                  MaterialButton botao) {
        if (botao == botaoAcompanhante) {
            // Segundo toque no mesmo botão desmarca, senão uma escolha errada
            // só se corrigia a sair do ecrã.
            selecionar(null, null);
            return;
        }
        Membro encontrado = null;
        if (rede != null) {
            for (Membro membro : rede) {
                if (membro.getPapel() == papel) {
                    encontrado = membro;
                    break;
                }
            }
        }
        if (encontrado == null) {
            Toast.makeText(this,
                    "Ninguém com o papel \"" + papel.getEtiqueta()
                            + "\" na rede de apoio. Use \"" + ETIQUETA_OUTRO + "\".",
                    Toast.LENGTH_LONG).show();
            return;
        }
        selecionar(encontrado.getId(), botao);
    }

    /**
     * "Outro…": lista a rede de apoio toda, para os papéis que não têm botão
     * no wireframe. O idoso fica de fora, porque não se acompanha a si mesmo.
     */
    private void escolherDaRede(List<Membro> rede) {
        List<Membro> candidatos = new ArrayList<>();
        if (rede != null) {
            for (Membro membro : rede) {
                if (membro.getPapel() != PapelMembro.IDOSO) {
                    candidatos.add(membro);
                }
            }
        }
        if (candidatos.isEmpty()) {
            Toast.makeText(this,
                    "A rede de apoio está vazia. Adicione pessoas no ecrã Comunidade.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        List<String> opcoes = new ArrayList<>();
        for (Membro membro : candidatos) {
            opcoes.add(membro.getPapel() == null
                    ? membro.getNome()
                    : membro.getNome() + " · " + membro.getPapel().getEtiqueta());
        }
        if (botaoAcompanhante == btnOutro) {
            opcoes.add("Ninguém acompanha");
        }

        new AlertDialog.Builder(this)
                .setTitle("Quem acompanha?")
                .setItems(opcoes.toArray(new String[0]), (d, qual) -> {
                    if (qual >= candidatos.size()) {
                        btnOutro.setText(ETIQUETA_OUTRO);
                        selecionar(null, null);
                        return;
                    }
                    Membro escolhido = candidatos.get(qual);
                    btnOutro.setText(escolhido.getNome());
                    selecionar(escolhido.getId(), btnOutro);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /** Guarda a escolha e põe os botões a dizer a verdade sobre ela. */
    private void selecionar(Long id, MaterialButton botao) {
        acompanhanteId = id;
        botaoAcompanhante = botao;
        if (botao != btnOutro) {
            btnOutro.setText(ETIQUETA_OUTRO);
        }
        pintarAcompanhantes();
    }

    private void pintarAcompanhantes() {
        pintar(btnFilha, botaoAcompanhante == btnFilha);
        pintar(btnNeto, botaoAcompanhante == btnNeto);
        pintar(btnEnfermeiro, botaoAcompanhante == btnEnfermeiro);
        pintar(btnOutro, botaoAcompanhante == btnOutro);
    }

    private void escolherLembrete(int minutos) {
        lembreteMinutos = minutos;
        pintarLembretes();
    }

    private void pintarLembretes() {
        pintar(btn1Hora, lembreteMinutos == LEMBRETE_HORA);
        pintar(btn1Dia, lembreteMinutos == LEMBRETE_DIA);
        pintar(btn1Semana, lembreteMinutos == LEMBRETE_SEMANA);
    }

    private void pintar(MaterialButton botao, boolean ativo) {
        int verde = ContextCompat.getColor(this, R.color.vital_green);
        int navy = ContextCompat.getColor(this, R.color.vital_navy);
        int branco = ContextCompat.getColor(this, R.color.white);

        botao.setBackgroundTintList(ColorStateList.valueOf(ativo ? verde : branco));
        botao.setTextColor(ativo ? branco : navy);
        botao.setStrokeColor(ColorStateList.valueOf(navy));
        botao.setStrokeWidth(ativo ? 0 : 3);
    }

    private void mostrarData(EditText campo) {
        campo.setText(dataEscolhida.format(
                java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
    }

    private void mostrarHora(EditText campo) {
        campo.setText(horaEscolhida.format(
                java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
    }
}
