package pt.ubi.di.pdm.vital;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import pt.ubi.di.pdm.vital.data.model.Membro;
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

    private EmergenciaViewModel modelo;
    private Membro membroPrincipal;
    private Membro membroSegundo;
    private Membro membroEmEdicao;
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
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_emergencia);
        EnquadramentoEcra.aplicar(this);

        modelo = new ViewModelProvider(this).get(EmergenciaViewModel.class);

        TextView tvNomePrincipal = findViewById(R.id.tvNomeContactoPrincipal);
        TextView tvNumeroPrincipal = findViewById(R.id.tvNumeroContactoPrincipal);
        ImageView ivFotoPrincipal = findViewById(R.id.ivFotoContactoPrincipal);
        View tvFotoPrincipal = findViewById(R.id.tvFotoContactoPrincipal);

        TextView tvNomeSegundo = findViewById(R.id.tvNomeSegundoContacto);
        TextView tvNumeroSegundo = findViewById(R.id.tvNumeroSegundoContacto);
        ImageView ivFotoSegundo = findViewById(R.id.ivFotoSegundoContacto);
        View tvFotoSegundo = findViewById(R.id.tvFotoSegundoContacto);

        View btnLigarPrincipal = findViewById(R.id.btnLigarPrincipal);
        View btnLigarSecundario = findViewById(R.id.btnLigarSecundario);

        modelo.getContactos().observe(this, contactos -> {
            membroPrincipal = contacto(contactos, 0);
            membroSegundo = contacto(contactos, 1);

            if (membroPrincipal != null) {
                tvNomePrincipal.setText(membroPrincipal.getNome());
                tvNumeroPrincipal.setText(texto(membroPrincipal.getTelefone()));
                numeroPrincipal = membroPrincipal.getTelefone();
                btnLigarPrincipal.setVisibility(View.VISIBLE);
                FotosUtil.mostrarFotoOuPlaceholder(
                        ivFotoPrincipal, tvFotoPrincipal, membroPrincipal.getFotoUri());
            } else {
                tvNomePrincipal.setText("Sem contacto principal");
                tvNumeroPrincipal.setText("—");
                numeroPrincipal = null;
                btnLigarPrincipal.setVisibility(View.GONE);
                FotosUtil.mostrarFotoOuPlaceholder(ivFotoPrincipal, tvFotoPrincipal, null);
            }

            if (membroSegundo != null) {
                tvNomeSegundo.setText(membroSegundo.getNome());
                tvNumeroSegundo.setText(texto(membroSegundo.getTelefone()));
                numeroSegundo = membroSegundo.getTelefone();
                btnLigarSecundario.setVisibility(View.VISIBLE);
                FotosUtil.mostrarFotoOuPlaceholder(
                        ivFotoSegundo, tvFotoSegundo, membroSegundo.getFotoUri());
            } else {
                tvNomeSegundo.setText("Sem segundo contacto");
                tvNumeroSegundo.setText("—");
                numeroSegundo = null;
                btnLigarSecundario.setVisibility(View.GONE);
                FotosUtil.mostrarFotoOuPlaceholder(ivFotoSegundo, tvFotoSegundo, null);
            }
        });

        findViewById(R.id.cardFotoContactoPrincipal).setOnClickListener(v -> {
            if (membroPrincipal != null) {
                mostrarDialogoFoto(membroPrincipal);
            }
        });

        findViewById(R.id.cardFotoSegundoContacto).setOnClickListener(v -> {
            if (membroSegundo != null) {
                mostrarDialogoFoto(membroSegundo);
            }
        });

        btnLigarPrincipal.setOnClickListener(v -> ligar(numeroPrincipal));
        btnLigarSecundario.setOnClickListener(v -> ligar(numeroSegundo));
        findViewById(R.id.btnLigar112).setOnClickListener(v -> ligar("112"));
        findViewById(R.id.btnVoltarEmergencia).setOnClickListener(v -> finish());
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
