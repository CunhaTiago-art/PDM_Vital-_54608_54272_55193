package pt.ubi.di.pdm.vital;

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
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.PapelMembro;
import pt.ubi.di.pdm.vital.ui.emergencia.EmergenciaViewModel;
import pt.ubi.di.pdm.vital.util.Chamadas;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;
import pt.ubi.di.pdm.vital.util.FotosUtil;

/**
 * Emergência.
 *
 * Os contactos vêm da tabela de membros, ordenados pela coluna ordemEmergencia:
 * 1 é o contacto principal, 2 o segundo. Não estão escritos no código nem no
 * layout, por isso mudar o contacto principal é alterar um número na base de dados.
 *
 * A chamada é feita com ACTION_DIAL, que abre o marcador com o número já escrito
 * mas deixa a decisão final à pessoa. ACTION_CALL ligaria sozinho e exigiria uma
 * permissão perigosa — numa app para idosos, um toque acidental não deve iniciar
 * uma chamada.
 */
public class EmergenciaActivity extends AppCompatActivity {

    private static final PapelMembro[] PAPEIS_REDE = {
            PapelMembro.FILHA,
            PapelMembro.FILHO,
            PapelMembro.NETO,
            PapelMembro.NETA,
            PapelMembro.ENFERMEIRO,
            PapelMembro.TERAPEUTA,
            PapelMembro.CUIDADOR
    };

    private EmergenciaViewModel modelo;
    private Membro membroPrincipal;
    private Membro membroSegundo;
    private Membro membroEmEdicao;
    /** Chave do caminho da foto da camara, para nao ficar orfa ao rodar o ecra. */
    private static final String ESTADO_FICHEIRO_CAMARA = "ficheiroCamara";

    private File ficheiroFotoCamara;

    private String numeroPrincipal;
    private String numeroSegundo;

    private final ActivityResultLauncher<Uri> lancarCamara =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), sucesso -> {
                if (Boolean.TRUE.equals(sucesso) && ficheiroFotoCamara != null
                        && membroEmEdicao != null
                        && FotosUtil.comprimirFicheiro(ficheiroFotoCamara)) {
                    guardarNovaFoto(membroEmEdicao, ficheiroFotoCamara.getAbsolutePath());
                } else if (ficheiroFotoCamara != null && ficheiroFotoCamara.exists()) {
                    FotosUtil.apagarFoto(ficheiroFotoCamara.getAbsolutePath());
                }
            });

    private final ActivityResultLauncher<String> lancarGaleria =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null || membroEmEdicao == null) {
                    return;
                }
                String caminho = FotosUtil.copiarDaGaleria(this, uri, "contacto");
                if (caminho != null) {
                    guardarNovaFoto(membroEmEdicao, caminho);
                } else {
                    Toast.makeText(this, "Não foi possível carregar a foto.", Toast.LENGTH_SHORT).show();
                }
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
        setContentView(R.layout.activity_emergencia);
        EnquadramentoEcra.aplicar(this);

        if (savedInstanceState != null) {
            String caminhoCamara = savedInstanceState.getString(ESTADO_FICHEIRO_CAMARA);
            ficheiroFotoCamara = caminhoCamara == null ? null : new File(caminhoCamara);
        }

        modelo = new ViewModelProvider(this).get(EmergenciaViewModel.class);

        boolean modoCuidador = !new SessionManager(this).isIdoso();

        TextView tvTitulo = findViewById(R.id.tvTituloEmergencia);
        TextView tvInstrucao = findViewById(R.id.tvInstrucaoEmergencia);
        View btnLigar112 = findViewById(R.id.btnLigar112);
        View btnLigarPrincipal = findViewById(R.id.btnLigarPrincipal);
        View btnLigarSecundario = findViewById(R.id.btnLigarSecundario);

        if (modoCuidador) {
            tvTitulo.setText("Gerir Contactos de Emergência");
            tvInstrucao.setText("Toque nos cartões para editar os contactos e toque na foto para a alterar.");
            btnLigar112.setVisibility(View.GONE);
            btnLigarPrincipal.setVisibility(View.GONE);
            btnLigarSecundario.setVisibility(View.GONE);
        }

        TextView tvNomePrincipal = findViewById(R.id.tvNomeContactoPrincipal);
        TextView tvNumeroPrincipal = findViewById(R.id.tvNumeroContactoPrincipal);
        ImageView ivFotoPrincipal = findViewById(R.id.ivFotoContactoPrincipal);
        View tvFotoPrincipal = findViewById(R.id.tvFotoContactoPrincipal);

        TextView tvNomeSegundo = findViewById(R.id.tvNomeSegundoContacto);
        TextView tvNumeroSegundo = findViewById(R.id.tvNumeroSegundoContacto);
        ImageView ivFotoSegundo = findViewById(R.id.ivFotoSegundoContacto);
        View tvFotoSegundo = findViewById(R.id.tvFotoSegundoContacto);

        modelo.getContactos().observe(this, contactos -> {
            membroPrincipal = contacto(contactos, 0);
            membroSegundo = contacto(contactos, 1);

            if (membroPrincipal != null) {
                tvNomePrincipal.setText(membroPrincipal.getNome());
                tvNumeroPrincipal.setText(texto(membroPrincipal.getTelefone()));
                numeroPrincipal = membroPrincipal.getTelefone();
                btnLigarPrincipal.setVisibility(modoCuidador ? View.GONE : View.VISIBLE);
                FotosUtil.mostrarFotoOuPlaceholder(
                        ivFotoPrincipal, tvFotoPrincipal, membroPrincipal.getFotoUri());
            } else {
                tvNomePrincipal.setText("Sem contacto principal");
                tvNumeroPrincipal.setText(modoCuidador
                        ? "Toque para adicionar"
                        : "Peça ao seu cuidador para configurar");
                numeroPrincipal = null;
                btnLigarPrincipal.setVisibility(View.GONE);
                FotosUtil.mostrarFotoOuPlaceholder(ivFotoPrincipal, tvFotoPrincipal, null);
            }

            if (membroSegundo != null) {
                tvNomeSegundo.setText(membroSegundo.getNome());
                tvNumeroSegundo.setText(texto(membroSegundo.getTelefone()));
                numeroSegundo = membroSegundo.getTelefone();
                btnLigarSecundario.setVisibility(modoCuidador ? View.GONE : View.VISIBLE);
                FotosUtil.mostrarFotoOuPlaceholder(
                        ivFotoSegundo, tvFotoSegundo, membroSegundo.getFotoUri());
            } else {
                tvNomeSegundo.setText("Sem segundo contacto");
                tvNumeroSegundo.setText(modoCuidador
                        ? "Toque para adicionar"
                        : "Peça ao seu cuidador para configurar");
                numeroSegundo = null;
                btnLigarSecundario.setVisibility(View.GONE);
                FotosUtil.mostrarFotoOuPlaceholder(ivFotoSegundo, tvFotoSegundo, null);
            }
        });

        // No Modo Idoso este ecrã só serve para ligar. Configurar contactos é
        // tarefa do cuidador: mexer aqui por engano deixaria o idoso sem forma
        // de pedir ajuda, que é o contrário do que o ecrã existe para fazer.
        View cardContactoPrincipal = findViewById(R.id.cardContactoPrincipal);
        cardContactoPrincipal.setOnClickListener(v -> {
            if (modoCuidador) {
                mostrarDialogoContacto(membroPrincipal, 1);
            } else if (membroPrincipal != null) {
                ligar(numeroPrincipal);
            } else {
                avisarQueFaltaContacto();
            }
        });

        View cardSegundoContacto = findViewById(R.id.cardSegundoContacto);
        cardSegundoContacto.setOnClickListener(v -> {
            if (modoCuidador) {
                mostrarDialogoContacto(membroSegundo, 2);
            } else if (membroSegundo != null) {
                ligar(numeroSegundo);
            } else {
                avisarQueFaltaContacto();
            }
        });

        if (modoCuidador) {
            cardContactoPrincipal.setOnLongClickListener(v -> {
                mostrarDialogoContacto(membroPrincipal, 1);
                return true;
            });
            cardSegundoContacto.setOnLongClickListener(v -> {
                mostrarDialogoContacto(membroSegundo, 2);
                return true;
            });

            findViewById(R.id.cardFotoContactoPrincipal).setOnClickListener(v -> {
                if (membroPrincipal != null) {
                    mostrarDialogoFoto(membroPrincipal);
                } else {
                    mostrarDialogoContacto(null, 1);
                }
            });

            findViewById(R.id.cardFotoSegundoContacto).setOnClickListener(v -> {
                if (membroSegundo != null) {
                    mostrarDialogoFoto(membroSegundo);
                } else {
                    mostrarDialogoContacto(null, 2);
                }
            });
        } else {
            // Tocar na foto faz o mesmo que tocar no cartão: liga.
            findViewById(R.id.cardFotoContactoPrincipal).setOnClickListener(
                    v -> cardContactoPrincipal.performClick());
            findViewById(R.id.cardFotoSegundoContacto).setOnClickListener(
                    v -> cardSegundoContacto.performClick());
        }

        btnLigarPrincipal.setOnClickListener(v -> ligar(numeroPrincipal));
        btnLigarSecundario.setOnClickListener(v -> ligar(numeroSegundo));
        btnLigar112.setOnClickListener(v -> ligar("112"));
        findViewById(R.id.btnVoltarEmergencia).setOnClickListener(v -> finish());
    }

    /** O idoso não configura contactos: é avisado de quem o pode fazer. */
    private void avisarQueFaltaContacto() {
        Toast.makeText(this,
                "Este contacto ainda não está configurado. Peça ao seu cuidador.",
                Toast.LENGTH_LONG).show();
    }

    private void mostrarDialogoFoto(Membro membro) {
        membroEmEdicao = membro;
        List<String> opcoes = new ArrayList<>();
        opcoes.add("Tirar foto");
        opcoes.add("Escolher da galeria");
        if (membro.getFotoUri() != null && !membro.getFotoUri().trim().isEmpty()) {
            opcoes.add("Remover foto");
        }

        new AlertDialog.Builder(this)
                .setTitle("Foto de " + membro.getNome())
                .setItems(opcoes.toArray(new String[0]), (d, qual) -> {
                    if (qual == 0) {
                        ficheiroFotoCamara = FotosUtil.criarFicheiroFoto(this, "contacto");
                        Uri uri = FotosUtil.uriParaFicheiro(this, ficheiroFotoCamara);
                        lancarCamara.launch(uri);
                    } else if (qual == 1) {
                        lancarGaleria.launch("image/*");
                    } else if (qual == 2) {
                        guardarNovaFoto(membro, null);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void guardarNovaFoto(Membro membro, String novoCaminho) {
        String antiga = membro.getFotoUri();
        membro.setFotoUri(novoCaminho);
        modelo.guardarMembro(membro);
        if (antiga != null && !antiga.equals(novoCaminho)) {
            FotosUtil.apagarFoto(antiga);
        }
    }

    private void mostrarDialogoContacto(Membro existente, int ordemSeNovo) {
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
        etTelefone.setHint("Telefone (ex.: 912 345 678)");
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

        String titulo;
        if (editar) {
            titulo = "Editar contacto de emergência";
        } else {
            titulo = ordemSeNovo == 1
                    ? "Adicionar contacto principal"
                    : "Adicionar segundo contacto";
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(titulo)
                .setView(container)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (d, w) -> {
                    String nome = etNome.getText().toString().trim();
                    if (nome.isEmpty()) {
                        Toast.makeText(this, "Indique o nome do contacto.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String tel = etTelefone.getText().toString().trim();
                    if (tel.isEmpty()) {
                        Toast.makeText(this, "Indique o número de telefone.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Membro alvo = editar ? existente : new Membro();
                    alvo.setNome(nome);
                    alvo.setPapel(PAPEIS_REDE[spPapel.getSelectedItemPosition()]);
                    alvo.setTelefone(tel);
                    if (!editar) {
                        alvo.setOrdemEmergencia(ordemSeNovo);
                        alvo.setPodeVerHistorial(true);
                        alvo.setRecebeAvisos(true);
                    }
                    modelo.guardarMembro(alvo);
                    Toast.makeText(this,
                            editar ? "Contacto atualizado." : "Contacto de emergência adicionado.",
                            Toast.LENGTH_SHORT).show();
                });

        if (editar) {
            builder.setNeutralButton("Remover", (d, w) -> confirmarRemocaoContacto(existente));
        }

        builder.show();
    }

    private void confirmarRemocaoContacto(Membro membro) {
        new AlertDialog.Builder(this)
                .setTitle("Remover contacto de emergência")
                .setMessage("Remover " + membro.getNome()
                        + " dos contactos de emergência? Continuará disponível na Comunidade.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Remover", (d, w) -> {
                    membro.setOrdemEmergencia(0);
                    modelo.guardarMembro(membro);
                    Toast.makeText(this, "Contacto removido da emergência.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }

    private Membro contacto(List<Membro> contactos, int indice) {
        return contactos != null && contactos.size() > indice ? contactos.get(indice) : null;
    }

    private String texto(String telefone) {
        return telefone == null || telefone.trim().isEmpty() ? "Sem número" : telefone;
    }

    private void ligar(String numero) {
        Chamadas.ligar(this, numero);
    }
}
