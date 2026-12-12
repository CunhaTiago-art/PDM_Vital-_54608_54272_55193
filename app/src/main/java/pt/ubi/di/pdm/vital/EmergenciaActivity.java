package pt.ubi.di.pdm.vital;

import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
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
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import pt.ubi.di.pdm.vital.data.SessionManager;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.PapelMembro;
import pt.ubi.di.pdm.vital.ui.emergencia.EmergenciaViewModel;
import pt.ubi.di.pdm.vital.util.Chamadas;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;
import pt.ubi.di.pdm.vital.util.FotosUtil;

/**
 * Emergência / Contactos.
 *
 * Os contactos vêm da tabela de membros, ordenados por ordemEmergencia
 * (1 = principal, 2 = segundo, 3+ = contactos adicionais).
 * Em Modo Cuidador permite adicionar novos contactos, editar e remover.
 */
public class EmergenciaActivity extends AppCompatActivity {

    private static final String[] OPCOES_PAPEL_CONTACTO = {
            "Filha/o",
            "Neta/o",
            "Terapeuta ocupacional",
            "Outro"
    };

    private EmergenciaViewModel modelo;
    private boolean modoCuidador;
    private Membro membroPrincipal;
    private Membro membroSegundo;
    private Membro membroEmEdicao;
    /** Chave do caminho da foto da câmara, para não ficar órfã ao rodar o ecrã. */
    private static final String ESTADO_FICHEIRO_CAMARA = "ficheiroCamara";

    private File ficheiroFotoCamara;

    private String numeroPrincipal;
    private String numeroSegundo;

    private final ActivityResultLauncher<Uri> lancarCamara =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), sucesso -> {
                File ficheiro = ficheiroFotoCamara;
                Membro alvo = membroEmEdicao;
                if (Boolean.TRUE.equals(sucesso) && ficheiro != null && alvo != null) {
                    FotosUtil.comprimirFicheiroAsync(ficheiro, ok -> {
                        if (Boolean.TRUE.equals(ok)) {
                            guardarNovaFoto(alvo, ficheiro.getAbsolutePath());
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
                Membro alvo = membroEmEdicao;
                if (uri == null || alvo == null) {
                    return;
                }
                FotosUtil.copiarDaGaleriaAsync(this, uri, "contacto", caminho -> {
                    if (caminho != null) {
                        guardarNovaFoto(alvo, caminho);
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
        setContentView(R.layout.activity_emergencia);
        EnquadramentoEcra.aplicar(this);

        if (savedInstanceState != null) {
            String caminhoCamara = savedInstanceState.getString(ESTADO_FICHEIRO_CAMARA);
            ficheiroFotoCamara = caminhoCamara == null ? null : new File(caminhoCamara);
        }

        modelo = new ViewModelProvider(this).get(EmergenciaViewModel.class);
        modoCuidador = !new SessionManager(this).isIdoso();

        TextView tvTitulo = findViewById(R.id.tvTituloEmergencia);
        TextView tvInstrucao = findViewById(R.id.tvInstrucaoEmergencia);
        View btnLigar112 = findViewById(R.id.btnLigar112);
        View btnAdicionarContacto = findViewById(R.id.btnAdicionarContacto);
        View btnLigarPrincipal = findViewById(R.id.btnLigarPrincipal);
        View btnLigarSecundario = findViewById(R.id.btnLigarSecundario);
        LinearLayout llContactosAdicionais = findViewById(R.id.llContactosAdicionais);

        if (modoCuidador) {
            tvTitulo.setText("Gerir Contactos");
            tvInstrucao.setText("Toque nos cartões para editar, na foto para a alterar ou adicione novos contactos.");
            btnLigar112.setVisibility(View.GONE);
            btnAdicionarContacto.setVisibility(View.VISIBLE);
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
                tvNumeroPrincipal.setText(textoComPapel(membroPrincipal));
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
                tvNumeroSegundo.setText(textoComPapel(membroSegundo));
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

            desenharContactosAdicionais(llContactosAdicionais, contactos);
        });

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

            btnAdicionarContacto.setOnClickListener(v -> {
                int ordemSugerida;
                if (membroPrincipal == null) {
                    ordemSugerida = 1;
                } else if (membroSegundo == null) {
                    ordemSugerida = 2;
                } else {
                    ordemSugerida = 0; // próximo número livre na base de dados
                }
                mostrarDialogoContacto(null, ordemSugerida);
            });
        } else {
            findViewById(R.id.cardFotoContactoPrincipal).setOnClickListener(
                    v -> cardContactoPrincipal.performClick());
            findViewById(R.id.cardFotoSegundoContacto).setOnClickListener(
                    v -> cardSegundoContacto.performClick());
        }

        btnLigarPrincipal.setOnClickListener(v -> ligar(numeroPrincipal));
        btnLigarSecundario.setOnClickListener(v -> ligar(numeroSegundo));
        // O 112 pede confirmação. O botão é grande e está no ecrã principal da
        // Emergência, de propósito, para ser fácil de acertar em pânico - e por
        // isso mesmo também é fácil de tocar sem querer.
        btnLigar112.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Chamada de emergência")
                .setMessage("Está a ligar para o 112. Tem a certeza?")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Sim, ligar", (d, w) -> ligar("112"))
                .show());
        findViewById(R.id.btnVoltarEmergencia).setOnClickListener(v -> finish());
    }

    private void desenharContactosAdicionais(LinearLayout container, List<Membro> contactos) {
        container.removeAllViews();
        if (contactos == null || contactos.size() <= 2) {
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 2; i < contactos.size(); i++) {
            Membro membro = contactos.get(i);
            View item = inflater.inflate(R.layout.item_contacto_adicional, container, false);

            TextView tvPapel = item.findViewById(R.id.tvPapelContactoExtra);
            TextView tvNome = item.findViewById(R.id.tvNomeContactoExtra);
            TextView tvNumero = item.findViewById(R.id.tvNumeroContactoExtra);
            ImageView ivFoto = item.findViewById(R.id.ivFotoContactoExtra);
            View tvFoto = item.findViewById(R.id.tvFotoContactoExtra);
            View cardFoto = item.findViewById(R.id.cardFotoContactoExtra);
            View btnLigar = item.findViewById(R.id.btnLigarContactoExtra);

            tvPapel.setText(etiquetaPapelContacto(membro.getPapel()).toUpperCase(Locale.getDefault()));
            tvNome.setText(membro.getNome());
            tvNumero.setText(texto(membro.getTelefone()));
            FotosUtil.mostrarFotoOuPlaceholder(ivFoto, tvFoto, membro.getFotoUri());

            if (modoCuidador) {
                btnLigar.setVisibility(View.GONE);
                item.setOnClickListener(v -> mostrarDialogoContacto(membro, membro.getOrdemEmergencia()));
                cardFoto.setOnClickListener(v -> mostrarDialogoFoto(membro));
            } else {
                btnLigar.setVisibility(View.VISIBLE);
                View.OnClickListener acaoLigar = v -> ligar(membro.getTelefone());
                item.setOnClickListener(acaoLigar);
                cardFoto.setOnClickListener(acaoLigar);
                btnLigar.setOnClickListener(acaoLigar);
            }

            container.addView(item);
        }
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
            FotosUtil.apagarFotoAsync(antiga);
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
        tvLabelPapel.setText("Relação / Papel");
        tvLabelPapel.setTextSize(14f);
        tvLabelPapel.setTextColor(ContextCompat.getColor(this, R.color.vital_gray));
        tvLabelPapel.setPadding(0, dp(12), 0, dp(4));
        container.addView(tvLabelPapel);

        Spinner spPapel = new Spinner(this);
        ArrayAdapter<String> adapterPapel = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, OPCOES_PAPEL_CONTACTO);
        spPapel.setAdapter(adapterPapel);
        spPapel.setSelection(editar ? indicePapelContacto(existente.getPapel()) : 0);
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
            titulo = "Editar contacto";
        } else if (ordemSeNovo == 1) {
            titulo = "Adicionar contacto principal";
        } else if (ordemSeNovo == 2) {
            titulo = "Adicionar segundo contacto";
        } else {
            titulo = "Adicionar contacto";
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
                    alvo.setPapel(papelParaIndiceContacto(
                            spPapel.getSelectedItemPosition(),
                            editar ? existente.getPapel() : null));
                    alvo.setTelefone(tel);
                    if (!editar) {
                        alvo.setPodeVerHistorial(true);
                        alvo.setRecebeAvisos(true);
                        modelo.guardarContactoEmergencia(alvo, ordemSeNovo);
                    } else {
                        modelo.guardarMembro(alvo);
                    }
                    Toast.makeText(this,
                            editar ? "Contacto atualizado." : "Contacto adicionado.",
                            Toast.LENGTH_SHORT).show();
                });

        if (editar) {
            builder.setNeutralButton("Remover", (d, w) -> confirmarRemocaoContacto(existente));
        }

        builder.show();
    }

    /** Mapeia o papel guardado para uma das 4 opções: Filha/o, Neta/o, Terapeuta ocupacional, Outro. */
    public static int indicePapelContacto(PapelMembro papel) {
        if (papel == PapelMembro.FILHA || papel == PapelMembro.FILHO) {
            return 0;
        }
        if (papel == PapelMembro.NETA || papel == PapelMembro.NETO) {
            return 1;
        }
        if (papel == PapelMembro.TERAPEUTA) {
            return 2;
        }
        return 3;
    }

    /** Converte o índice selecionado no Spinner de volta para PapelMembro preservando género existente. */
    public static PapelMembro papelParaIndiceContacto(int indice, PapelMembro papelAtual) {
        switch (indice) {
            case 0:
                return papelAtual == PapelMembro.FILHO ? PapelMembro.FILHO : PapelMembro.FILHA;
            case 1:
                return papelAtual == PapelMembro.NETO ? PapelMembro.NETO : PapelMembro.NETA;
            case 2:
                return PapelMembro.TERAPEUTA;
            default:
                return PapelMembro.OUTRO;
        }
    }

    private static String etiquetaPapelContacto(PapelMembro papel) {
        return OPCOES_PAPEL_CONTACTO[indicePapelContacto(papel)];
    }

    private String textoComPapel(Membro membro) {
        String tel = texto(membro.getTelefone());
        if (membro.getPapel() == null) {
            return tel;
        }
        return etiquetaPapelContacto(membro.getPapel()) + " · " + tel;
    }

    private void confirmarRemocaoContacto(Membro membro) {
        new AlertDialog.Builder(this)
                .setTitle("Remover contacto")
                .setMessage("Remover " + membro.getNome()
                        + " dos contactos de emergência? Continuará disponível na Comunidade.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Remover", (d, w) -> {
                    membro.setOrdemEmergencia(0);
                    modelo.guardarMembro(membro);
                    Toast.makeText(this, "Contacto removido.", Toast.LENGTH_SHORT).show();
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
