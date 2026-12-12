package pt.ubi.di.pdm.vital;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

import pt.ubi.di.pdm.vital.alarmes.NotificacoesChat;
import pt.ubi.di.pdm.vital.data.model.Membro;
import pt.ubi.di.pdm.vital.data.model.MensagemComAutor;
import pt.ubi.di.pdm.vital.data.model.PapelMembro;
import pt.ubi.di.pdm.vital.ui.chat.ChatAdapter;
import pt.ubi.di.pdm.vital.ui.chat.ChatViewModel;
import pt.ubi.di.pdm.vital.util.EnquadramentoEcra;

/**
 * Chat da família.
 *
 * Activity -> ViewModel -> VitalRepository -> Room (com sincronização Firestore por trás).
 * Em Modo Cuidador inclui ainda uma zona dedicada para remover pessoas que não pertençam ao grupo.
 */
public class ChatFamiliaActivity extends AppCompatActivity {

    private ChatViewModel modelo;
    private ChatAdapter adaptador;
    private RecyclerView lista;
    private EditText etMensagem;
    private MaterialButton btnGerirGrupo;
    private View cardGerirGrupo;
    private LinearLayout llMembrosGrupo;
    private List<Membro> redeAtual;
    private boolean painelGrupoAberto;

    private final ActivityResultLauncher<Intent> lancarDitadoVoz =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), resultado -> {
                if (resultado.getResultCode() != RESULT_OK || resultado.getData() == null) {
                    return;
                }
                ArrayList<String> resultados = resultado.getData()
                        .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (resultados == null || resultados.isEmpty()) {
                    return;
                }
                String falado = resultados.get(0);
                if (falado == null || falado.trim().isEmpty()) {
                    return;
                }
                String atual = etMensagem.getText().toString();
                String novoTexto = atual.trim().isEmpty()
                        ? falado.trim()
                        : atual.trim() + " " + falado.trim();
                etMensagem.setText(novoTexto);
                etMensagem.setSelection(novoTexto.length());
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_familia);
        EnquadramentoEcra.aplicar(this);

        modelo = new ViewModelProvider(this).get(ChatViewModel.class);

        etMensagem = findViewById(R.id.etMensagemChat);
        TextView tvMembros = findViewById(R.id.tvMembrosChat);
        lista = findViewById(R.id.rvChatMensagens);
        btnGerirGrupo = findViewById(R.id.btnGerirGrupoChat);
        cardGerirGrupo = findViewById(R.id.cardGerirGrupoChat);
        llMembrosGrupo = findViewById(R.id.llMembrosGrupoChat);

        if (modelo.isCuidador()) {
            btnGerirGrupo.setVisibility(View.VISIBLE);
            btnGerirGrupo.setOnClickListener(v -> {
                painelGrupoAberto = !painelGrupoAberto;
                cardGerirGrupo.setVisibility(painelGrupoAberto ? View.VISIBLE : View.GONE);
                btnGerirGrupo.setText(painelGrupoAberto
                        ? "Fechar gestão do grupo ▴"
                        : "Gerir pessoas do grupo ▾");
                if (painelGrupoAberto) {
                    desenharListaGestaoGrupo(redeAtual);
                }
            });
        }

        // ---------- Lista de mensagens ----------
        adaptador = new ChatAdapter();
        adaptador.setMeuId(modelo.getMeuId());
        lista.setLayoutManager(new LinearLayoutManager(this));
        lista.setAdapter(adaptador);

        modelo.getMensagens().observe(this, mensagens -> {
            long meuId = modelo.getMeuId();
            adaptador.submeter(mensagens, meuId);
            if (mensagens != null && !mensagens.isEmpty()) {
                lista.post(() -> lista.scrollToPosition(adaptador.getItemCount() - 1));
                for (MensagemComAutor item : mensagens) {
                    if (item.mensagem != null && !item.mensagem.isLida()
                            && item.mensagem.getAutorId() != meuId) {
                        modelo.marcarComoLido();
                        break;
                    }
                }
            }
        });

        // ---------- Subtítulo e gestão do grupo ----------
        modelo.getRede().observe(this, membros -> {
            redeAtual = membros;
            tvMembros.setText(descreverRede(membros));
            if (modelo.isCuidador() && painelGrupoAberto) {
                desenharListaGestaoGrupo(membros);
            }
        });

        // ---------- Botões ----------
        findViewById(R.id.btnVoltarChat).setOnClickListener(v -> finish());

        findViewById(R.id.btnEnviarChat).setOnClickListener(v -> {
            String texto = etMensagem.getText().toString().trim();
            if (texto.isEmpty()) {
                return;
            }
            if (modelo.getMeuId() == 0) {
                Toast.makeText(this,
                        "Volte ao ecrã inicial e indique o seu nome.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            modelo.enviar(texto);
            etMensagem.setText("");
        });

        findViewById(R.id.btnVozChat).setOnClickListener(v -> iniciarDitadoVoz());
    }

    @Override
    protected void onResume() {
        super.onResume();
        NotificacoesChat.setChatAberto(true);
        NotificacoesChat.cancelar(this);
        adaptador.setMeuId(modelo.getMeuId());
        modelo.marcarComoLido();
    }

    @Override
    protected void onPause() {
        super.onPause();
        NotificacoesChat.setChatAberto(false);
    }

    private void desenharListaGestaoGrupo(List<Membro> membros) {
        llMembrosGrupo.removeAllViews();
        long meuId = modelo.getMeuId();
        List<Membro> removiveis = new ArrayList<>();
        if (membros != null) {
            for (Membro m : membros) {
                if (m.getId() != meuId && m.getPapel() != PapelMembro.IDOSO) {
                    removiveis.add(m);
                }
            }
        }

        if (removiveis.isEmpty()) {
            TextView vazio = new TextView(this);
            vazio.setText("Não há outras pessoas no grupo para remover.");
            vazio.setTextColor(ContextCompat.getColor(this, R.color.vital_gray));
            vazio.setTextSize(14f);
            llMembrosGrupo.addView(vazio);
            return;
        }

        int navy = ContextCompat.getColor(this, R.color.vital_navy);
        int vermelho = ContextCompat.getColor(this, R.color.vital_red);
        int branco = ContextCompat.getColor(this, R.color.white);

        for (Membro membro : removiveis) {
            LinearLayout linha = new LinearLayout(this);
            linha.setOrientation(LinearLayout.HORIZONTAL);
            linha.setGravity(Gravity.CENTER_VERTICAL);
            linha.setPadding(0, dp(4), 0, dp(4));

            TextView tvPessoa = new TextView(this);
            String label = membro.getPapel() != null
                    ? membro.getNome() + " · " + membro.getPapel().getEtiqueta()
                    : membro.getNome();
            tvPessoa.setText(label);
            tvPessoa.setTextColor(navy);
            tvPessoa.setTextSize(15f);
            tvPessoa.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams lpTexto = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lpTexto.setMarginEnd(dp(8));
            tvPessoa.setLayoutParams(lpTexto);

            MaterialButton btnRemover = new MaterialButton(this);
            btnRemover.setText("Remover");
            btnRemover.setAllCaps(false);
            btnRemover.setTextSize(14f);
            btnRemover.setTextColor(branco);
            btnRemover.setBackgroundTintList(ColorStateList.valueOf(vermelho));
            btnRemover.setInsetTop(0);
            btnRemover.setInsetBottom(0);
            btnRemover.setMinHeight(dp(40));
            btnRemover.setCornerRadius(dp(10));
            btnRemover.setOnClickListener(v -> confirmarRemocaoDoGrupo(membro));

            linha.addView(tvPessoa);
            linha.addView(btnRemover);
            llMembrosGrupo.addView(linha);
        }
    }

    private void confirmarRemocaoDoGrupo(Membro membro) {
        new AlertDialog.Builder(this)
                .setTitle("Remover do grupo")
                .setMessage("Remover " + membro.getNome()
                        + " do chat da família? Deixa de participar no grupo, mas as mensagens"
                        + " e as dúvidas que já escreveu ficam na conversa.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Remover", (d, w) -> {
                    modelo.removerDoGrupo(membro);
                    Toast.makeText(this, membro.getNome() + " removido do grupo.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void iniciarDitadoVoz() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-PT");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale a sua mensagem...");
        try {
            lancarDitadoVoz.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,
                    "Reconhecimento de voz não disponível neste telemóvel.",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Subtítulo do cabeçalho: "Ana, Tiago · K7M9P2" ou o estado da ligação. */
    private String descreverRede(List<Membro> membros) {
        if (!modelo.temFamilia()) {
            return "Só neste telemóvel · sem código de família";
        }
        List<String> nomes = new ArrayList<>();
        if (membros != null) {
            for (Membro membro : membros) {
                nomes.add(membro.getNome());
            }
        }
        if (nomes.isEmpty()) {
            return "Família " + modelo.getEtiquetaFamilia();
        }
        return String.join(", ", nomes) + " · " + modelo.getEtiquetaFamilia();
    }

    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }
}
