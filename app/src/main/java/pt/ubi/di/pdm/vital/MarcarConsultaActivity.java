package pt.ubi.di.pdm.vital;

import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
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

    /** Id da consulta a editar. Ausente ou 0 significa marcar uma nova. */
    public static final String EXTRA_CONSULTA_ID = "consultaId";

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
    private static final String ESTADO_CARREGADO = "jaCarregado";
    /** Valor no Bundle para "ninguem escolhido", porque o Bundle nao guarda null. */
    private static final long SEM_ACOMPANHANTE = -1L;

    private ConsultasViewModel modelo;

    private long consultaId;
    /** Estado e data originais, para editar não perder o que não se mexeu. */
    private EstadoConsulta estadoExistente;
    private long dataHoraOriginal;
    /** Campos que este formulário não mostra e que editar não pode apagar. */
    private String medicoExistente;
    private String notasExistentes;
    private boolean jaCarregado;

    private LocalDate dataEscolhida = LocalDate.now().plusDays(1);
    private LocalTime horaEscolhida = LocalTime.of(10, 0);

    private Long acompanhanteId;
    /** Botao que esta marcado, ou null se ainda ninguem foi escolhido. */
    private MaterialButton botaoAcompanhante;
    private int lembreteMinutos = LEMBRETE_DIA;

    private MaterialButton btnFilha;
    private MaterialButton btnNeto;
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
        consultaId = getIntent().getLongExtra(EXTRA_CONSULTA_ID, 0L);

        EditText etEspecialidade = findViewById(R.id.etEspecialidade);
        EditText etData = findViewById(R.id.etDataConsulta);
        EditText etHora = findViewById(R.id.etHoraConsulta);
        EditText etLocal = findViewById(R.id.etLocalConsulta);

        btnFilha = findViewById(R.id.btnAcompFilha);
        btnNeto = findViewById(R.id.btnAcompNeto);
        btnOutro = findViewById(R.id.btnAcompOutro);
        btn1Hora = findViewById(R.id.btnLembrete1Hora);
        btn1Dia = findViewById(R.id.btnLembrete1Dia);
        btn1Semana = findViewById(R.id.btnLembrete1Semana);

        if (savedInstanceState != null) {
            dataEscolhida = LocalDate.ofEpochDay(savedInstanceState.getLong(
                    ESTADO_DATA, dataEscolhida.toEpochDay()));
            horaEscolhida = LocalTime.ofSecondOfDay(savedInstanceState.getInt(
                    ESTADO_HORA, horaEscolhida.toSecondOfDay()));
            lembreteMinutos = savedInstanceState.getInt(ESTADO_LEMBRETE, lembreteMinutos);

            long guardado = savedInstanceState.getLong(ESTADO_ACOMPANHANTE, SEM_ACOMPANHANTE);
            acompanhanteId = guardado == SEM_ACOMPANHANTE ? null : guardado;
            botaoAcompanhante = botaoPorId(savedInstanceState.getInt(ESTADO_BOTAO, 0));

            jaCarregado = savedInstanceState.getBoolean(ESTADO_CARREGADO, false);
            String etiqueta = savedInstanceState.getString(ESTADO_ETIQUETA_OUTRO);
            if (etiqueta != null) {
                btnOutro.setText(etiqueta);
            }
        }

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
        // Botões agrupados ("Filha/o" e "Neta/o") e "Outro…" para escolher qualquer membro.
        modelo.getRede().observe(this, rede -> {
            btnFilha.setOnClickListener(v -> escolherPorPapeis(
                    rede, "Filha/o", btnFilha, PapelMembro.FILHA, PapelMembro.FILHO));
            btnNeto.setOnClickListener(v -> escolherPorPapeis(
                    rede, "Neta/o", btnNeto, PapelMembro.NETA, PapelMembro.NETO));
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

        // ---------- Marcar ou editar ----------
        View btnAlterar = findViewById(R.id.btnAlterarSemAvisar);
        MaterialButton btnGuardar = findViewById(R.id.btnGuardarConsulta);

        if (consultaId != 0) {
            ((TextView) findViewById(R.id.tvTituloMarcarConsulta)).setText("Editar consulta");
            btnGuardar.setText("\u2713  ALTERAR E AVISAR\nTODOS");
            btnAlterar.setVisibility(View.VISIBLE);
            btnAlterar.setOnClickListener(v -> guardar(etEspecialidade, etLocal, false));
            carregarExistente(etEspecialidade, etLocal, etData, etHora);
        }

        btnGuardar.setOnClickListener(v -> guardar(etEspecialidade, etLocal, true));
    }

    /**
     * Enche o formulário com a consulta que se vai editar, uma só vez.
     *
     * O jaCarregado vai no Bundle: sem ele, rodar o ecrã fazia o observador
     * disparar outra vez e escrever por cima do que a pessoa tinha mudado.
     */
    private void carregarExistente(EditText etEspecialidade, EditText etLocal,
                                   EditText etData, EditText etHora) {
        modelo.observarUma(consultaId).observe(this, consulta -> {
            if (consulta == null || jaCarregado) {
                return;
            }
            jaCarregado = true;
            estadoExistente = consulta.getEstado();
            dataHoraOriginal = consulta.getDataHora();
            medicoExistente = consulta.getMedico();
            notasExistentes = consulta.getNotas();

            etEspecialidade.setText(consulta.getEspecialidade());
            etLocal.setText(consulta.getLocal());

            LocalDateTime quando = DataUtil.paraDataHora(consulta.getDataHora());
            dataEscolhida = quando.toLocalDate();
            horaEscolhida = quando.toLocalTime();
            mostrarData(etData);
            mostrarHora(etHora);

            lembreteMinutos = consulta.getLembreteMinutos();
            pintarLembretes();

            acompanhanteId = consulta.getAcompanhanteId();
            mostrarAcompanhanteGuardado();
        });
    }

    /**
     * Marca o botão certo para o acompanhante que estava guardado.
     *
     * Só se sabe o papel dele depois de a rede chegar da base de dados, por
     * isso isto espera por ela em vez de pintar às cegas.
     */
    private void mostrarAcompanhanteGuardado() {
        if (acompanhanteId == null) {
            return;
        }
        modelo.getRede().observe(this, rede -> {
            if (acompanhanteId == null || botaoAcompanhante != null || rede == null) {
                return;
            }
            for (Membro membro : rede) {
                if (membro.getId() != acompanhanteId) {
                    continue;
                }
                // Os botões são grupos de papéis: Filha/o e Neta/o. Tudo o resto
                // vive debaixo do "Outro…", que passa a mostrar o nome da pessoa.
                PapelMembro papel = membro.getPapel();
                if (papel == PapelMembro.FILHA || papel == PapelMembro.FILHO) {
                    botaoAcompanhante = btnFilha;
                } else if (papel == PapelMembro.NETA || papel == PapelMembro.NETO) {
                    botaoAcompanhante = btnNeto;
                } else {
                    botaoAcompanhante = btnOutro;
                    btnOutro.setText(membro.getNome());
                }
                pintarAcompanhantes();
                return;
            }
        });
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
        estado.putBoolean(ESTADO_CARREGADO, jaCarregado);
    }

    /** O Bundle guarda o id da view, nao a referência; isto traduz de volta. */
    private MaterialButton botaoPorId(int id) {
        if (id == R.id.btnAcompFilha) {
            return btnFilha;
        }
        if (id == R.id.btnAcompNeto) {
            return btnNeto;
        }
        if (id == R.id.btnAcompOutro) {
            return btnOutro;
        }
        return null;
    }

    private void guardar(EditText etEspecialidade, EditText etLocal, boolean avisar) {
        String especialidade = etEspecialidade.getText().toString().trim();
        if (especialidade.isEmpty()) {
            etEspecialidade.setError("Indique a especialidade ou o motivo");
            etEspecialidade.requestFocus();
            return;
        }

        LocalDateTime quando = LocalDateTime.of(dataEscolhida, horaEscolhida);
        long millis = DataUtil.paraMillis(quando);
        // A editar uma consulta que já passou, mexer no local ou no acompanhante
        // não devia obrigar a mudar a data: só se recusa data passada nova.
        if (quando.isBefore(LocalDateTime.now()) && millis != dataHoraOriginal) {
            Toast.makeText(this, "Essa data já passou.", Toast.LENGTH_LONG).show();
            return;
        }

        Consulta consulta = new Consulta();
        consulta.setId(consultaId);
        consulta.setEspecialidade(especialidade);
        consulta.setDataHora(millis);
        consulta.setLocal(etLocal.getText().toString().trim());
        consulta.setAcompanhanteId(acompanhanteId);
        consulta.setLembreteMinutos(lembreteMinutos);
        consulta.setEstado(estadoExistente == null ? EstadoConsulta.AGENDADA : estadoExistente);
        // O médico e as notas não têm campo neste ecrã; sem isto, editar a
        // consulta apagava-os sem ninguém dar por nada.
        consulta.setMedico(medicoExistente);
        consulta.setNotas(notasExistentes);

        modelo.guardar(consulta);
        if (avisar) {
            modelo.avisarFamilia((consultaId == 0 ? "Consulta de " : "Mudança na consulta de ")
                    + especialidade + ": " + DataUtil.formatarDiaSemana(millis)
                    + " às " + DataUtil.formatarHora(millis) + ".");
        }
        Toast.makeText(this, consultaId == 0 ? "Consulta marcada." : "Consulta alterada.",
                Toast.LENGTH_SHORT).show();
        finish();
    }

    /** Botões agrupados ("Filha/o", "Neta/o"): seleciona se houver 1, ou abre lista se houver vários. */
    private void escolherPorPapeis(List<Membro> rede, String etiquetaGrupo,
                                   MaterialButton botao, PapelMembro... papeis) {
        if (botao == botaoAcompanhante) {
            selecionar(null, null);
            return;
        }
        List<Membro> encontrados = new ArrayList<>();
        if (rede != null) {
            for (Membro membro : rede) {
                for (PapelMembro papel : papeis) {
                    if (membro.getPapel() == papel) {
                        encontrados.add(membro);
                        break;
                    }
                }
            }
        }
        if (encontrados.isEmpty()) {
            Toast.makeText(this,
                    "Ninguém com o papel \"" + etiquetaGrupo
                            + "\" na rede de apoio. Use \"" + ETIQUETA_OUTRO + "\".",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (encontrados.size() == 1) {
            selecionar(encontrados.get(0).getId(), botao);
            return;
        }
        String[] opcoes = new String[encontrados.size()];
        for (int i = 0; i < encontrados.size(); i++) {
            Membro m = encontrados.get(i);
            opcoes[i] = m.getPapel() == null
                    ? m.getNome()
                    : m.getNome() + " · " + m.getPapel().getEtiqueta();
        }
        new AlertDialog.Builder(this)
                .setTitle("Escolher " + etiquetaGrupo)
                .setItems(opcoes, (d, qual) -> selecionar(encontrados.get(qual).getId(), botao))
                .setNegativeButton("Cancelar", null)
                .show();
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
