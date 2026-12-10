package pt.ubi.di.pdm.vital;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import pt.ubi.di.pdm.vital.data.model.DuvidaResumo;
import pt.ubi.di.pdm.vital.ui.duvidas.DuvidasAdapter;
import pt.ubi.di.pdm.vital.ui.duvidas.DuvidasViewModel;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;

/** Ecrã de Ajuda: lista de perguntas e pesquisa com debounce aplicada no SQL. */
public class DuvidasActivity extends AppCompatActivity {

    private static final long ATRASO_PESQUISA_MS = 250L;

    private DuvidasViewModel modelo;
    private final Handler handlerPesquisa = new Handler(Looper.getMainLooper());
    private Runnable tarefaPesquisa;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_duvidas);
        EnquadramentoEcra.aplicar(this);

        modelo = new ViewModelProvider(this).get(DuvidasViewModel.class);

        EditText etPesquisa = findViewById(R.id.etPesquisarDuvida);
        RecyclerView lista = findViewById(R.id.rvDuvidas);

        DuvidasAdapter adaptador = new DuvidasAdapter(this::abrirDuvida);
        lista.setLayoutManager(new LinearLayoutManager(this));
        lista.setAdapter(adaptador);
        modelo.getDuvidas().observe(this, adaptador::submeter);

        etPesquisa.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int i, int c, int a) {
            }

            @Override
            public void onTextChanged(CharSequence s, int i, int c, int a) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (tarefaPesquisa != null) {
                    handlerPesquisa.removeCallbacks(tarefaPesquisa);
                }
                String termo = s.toString();
                tarefaPesquisa = () -> modelo.pesquisar(termo);
                handlerPesquisa.postDelayed(tarefaPesquisa, ATRASO_PESQUISA_MS);
            }
        });

        findViewById(R.id.btnVoltarDuvidas).setOnClickListener(v -> finish());
        findViewById(R.id.btnFazerPergunta).setOnClickListener(v -> perguntar());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (tarefaPesquisa != null) {
            handlerPesquisa.removeCallbacks(tarefaPesquisa);
        }
    }

    private void abrirDuvida(DuvidaResumo item) {
        if (item.duvida.isResolvida()) {
            Toast.makeText(this, "Esta dúvida já está resolvida.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(item.duvida.getTitulo())
                .setMessage("Marcar esta dúvida como resolvida?")
                .setNegativeButton("Agora não", null)
                .setPositiveButton("Sim, está resolvida",
                        (d, w) -> modelo.marcarResolvida(item.duvida.getId()))
                .show();
    }

    private void perguntar() {
        if (!modelo.temAutor()) {
            Toast.makeText(this,
                    "Volte ao ecrã inicial e indique o seu nome.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        EditText campo = new EditText(this);
        campo.setHint("Ex.: o alarme não tocou, o que faço?");
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        campo.setTextSize(18f);

        int margem = (int) (24 * getResources().getDisplayMetrics().density);
        campo.setPadding(margem, margem, margem, margem);

        new AlertDialog.Builder(this)
                .setTitle("Fazer uma pergunta")
                .setView(campo)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Perguntar", (d, w) ->
                        modelo.criarDuvida(campo.getText().toString()))
                .show();
    }
}
