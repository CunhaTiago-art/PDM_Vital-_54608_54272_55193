package pt.ubi.di.pdm.vital.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Gestão local (offline-first) das fotos de medicamentos, perfis da Comunidade
 * e contactos de emergência.
 * Todas as imagens ficam comprimidas (máx. 800 px, JPEG) em {@code filesDir/fotos/},
 * com descodificação e compressão fora da thread principal e cache LRU em memória.
 */
public final class FotosUtil {

    public interface Callback<T> {
        void aoConcluir(T resultado);
    }

    private static final String TAG = "FotosUtil";
    private static final String PASTA_FOTOS = "fotos";
    private static final int MAX_DIMENSAO_PX = 800;
    private static final int QUALIDADE_JPEG = 85;
    private static final int MAX_CACHE_KB = Math.min(4 * 1024,
            (int) (Runtime.getRuntime().maxMemory() / 1024L / 16L));

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler HANDLER_UI = new Handler(Looper.getMainLooper());

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(
            Math.max(512, MAX_CACHE_KB)) {
        @Override
        protected int sizeOf(String chave, Bitmap valor) {
            return valor.getByteCount() / 1024;
        }
    };

    private FotosUtil() {
    }

    /** Liberta os bitmaps em cache (ex.: quando a app vai para segundo plano). */
    public static void limparCache() {
        CACHE.evictAll();
    }

    /** Cria um ficheiro novo dentro de filesDir/fotos/ pronto para receber uma foto. */
    public static File criarFicheiroFoto(Context context, String prefixo) {
        File pasta = new File(context.getFilesDir(), PASTA_FOTOS);
        if (!pasta.exists()) {
            //noinspection ResultOfMethodCallIgnored
            pasta.mkdirs();
        }
        String nome = prefixo + "_" + UUID.randomUUID().toString() + ".jpg";
        return new File(pasta, nome);
    }

    /** Devolve um content:// Uri seguro via FileProvider para a câmara escrever. */
    public static Uri uriParaFicheiro(Context context, File ficheiro) {
        return FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                ficheiro);
    }

    /** Versão assíncrona de {@link #comprimirFicheiro(File)} para não bloquear a UI. */
    public static void comprimirFicheiroAsync(File ficheiro, Callback<Boolean> callback) {
        EXECUTOR.execute(() -> {
            boolean ok = comprimirFicheiro(ficheiro);
            if (callback != null) {
                HANDLER_UI.post(() -> callback.aoConcluir(ok));
            }
        });
    }

    /** Redimensiona e comprime no próprio ficheiro uma foto tirada pela câmara. */
    public static boolean comprimirFicheiro(File ficheiro) {
        if (ficheiro == null || !ficheiro.exists()) {
            return false;
        }
        try {
            String caminho = ficheiro.getAbsolutePath();
            CACHE.remove(caminho);

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(caminho, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return false;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = calcularSampleSize(bounds.outWidth, bounds.outHeight);
            Bitmap original = BitmapFactory.decodeFile(caminho, opts);
            if (original == null) {
                return false;
            }

            Bitmap finalBmp = redimensionar(original);
            try (FileOutputStream out = new FileOutputStream(ficheiro)) {
                finalBmp.compress(Bitmap.CompressFormat.JPEG, QUALIDADE_JPEG, out);
            }
            if (finalBmp != original) {
                finalBmp.recycle();
            }
            original.recycle();
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Falha ao comprimir foto da câmara", e);
            return false;
        }
    }

    /** Versão assíncrona de {@link #copiarDaGaleria(Context, Uri, String)} para não bloquear a UI. */
    public static void copiarDaGaleriaAsync(Context context, Uri uriOrigem, String prefixo,
                                            Callback<String> callback) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            String caminho = copiarDaGaleria(app, uriOrigem, prefixo);
            if (callback != null) {
                HANDLER_UI.post(() -> callback.aoConcluir(caminho));
            }
        });
    }

    /**
     * Copia uma imagem escolhida na galeria para filesDir/fotos/, redimensionando para
     * no máximo 800 px em JPEG. Devolve o caminho absoluto do ficheiro local ou null.
     */
    public static String copiarDaGaleria(Context context, Uri uriOrigem, String prefixo) {
        if (uriOrigem == null) {
            return null;
        }
        File destino = criarFicheiroFoto(context, prefixo);
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver().openInputStream(uriOrigem)) {
                if (in == null) {
                    return null;
                }
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = calcularSampleSize(bounds.outWidth, bounds.outHeight);
            Bitmap original;
            try (InputStream in = context.getContentResolver().openInputStream(uriOrigem)) {
                if (in == null) {
                    return null;
                }
                original = BitmapFactory.decodeStream(in, null, opts);
            }
            if (original == null) {
                return null;
            }

            Bitmap finalBmp = redimensionar(original);
            try (FileOutputStream out = new FileOutputStream(destino)) {
                finalBmp.compress(Bitmap.CompressFormat.JPEG, QUALIDADE_JPEG, out);
            }
            if (finalBmp != original) {
                finalBmp.recycle();
            }
            original.recycle();
            return destino.getAbsolutePath();
        } catch (Exception e) {
            Log.e(TAG, "Falha ao copiar foto da galeria", e);
            if (destino.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destino.delete();
            }
            return null;
        }
    }

    /** Apaga um ficheiro de foto local fora da thread principal. */
    public static void apagarFotoAsync(String caminho) {
        if (caminho == null || caminho.trim().isEmpty()) {
            return;
        }
        CACHE.remove(caminho);
        EXECUTOR.execute(() -> apagarFoto(caminho));
    }

    /** Apaga um ficheiro de foto local se existir e invalida a respetiva cache. */
    public static void apagarFoto(String caminho) {
        if (caminho == null || caminho.trim().isEmpty()) {
            return;
        }
        CACHE.remove(caminho);
        try {
            File f = new File(caminho);
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        } catch (Exception e) {
            Log.w(TAG, "Não foi possível apagar foto antiga: " + caminho, e);
        }
    }

    /**
     * Mostra a foto no ImageView (instantaneamente se estiver em cache, ou carregando
     * em segundo plano sem bloquear a UI) ou mantém o placeholder visível se não existir.
     */
    public static void mostrarFotoOuPlaceholder(ImageView imageView, View placeholder, String caminho) {
        if (imageView == null) {
            return;
        }
        if (caminho == null || caminho.trim().isEmpty()) {
            imageView.setTag(null);
            aplicarPlaceholder(imageView, placeholder);
            return;
        }

        imageView.setTag(caminho);
        Bitmap emCache = CACHE.get(caminho);
        if (emCache != null && !emCache.isRecycled()) {
            aplicarBitmap(imageView, placeholder, emCache);
            return;
        }

        // Enquanto descodifica em segundo plano, limpa eventual imagem reciclada de outro item.
        aplicarPlaceholder(imageView, placeholder);
        EXECUTOR.execute(() -> {
            Bitmap bmp = descodificarFicheiro(caminho);
            if (bmp != null) {
                CACHE.put(caminho, bmp);
            }
            HANDLER_UI.post(() -> {
                if (!caminho.equals(imageView.getTag())) {
                    return;
                }
                if (bmp != null && !bmp.isRecycled()) {
                    aplicarBitmap(imageView, placeholder, bmp);
                } else {
                    aplicarPlaceholder(imageView, placeholder);
                }
            });
        });
    }

    private static Bitmap descodificarFicheiro(String caminho) {
        File ficheiro = new File(caminho);
        if (!ficheiro.exists()) {
            return null;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(caminho, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = calcularSampleSize(bounds.outWidth, bounds.outHeight);
            return BitmapFactory.decodeFile(caminho, opts);
        } catch (Exception e) {
            Log.e(TAG, "Falha ao descodificar foto: " + caminho, e);
            return null;
        }
    }

    private static void aplicarBitmap(ImageView imageView, View placeholder, Bitmap bmp) {
        imageView.setImageBitmap(bmp);
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setVisibility(View.VISIBLE);
        if (placeholder != null) {
            placeholder.setVisibility(View.GONE);
        }
    }

    private static void aplicarPlaceholder(ImageView imageView, View placeholder) {
        imageView.setImageDrawable(null);
        imageView.setVisibility(View.GONE);
        if (placeholder != null) {
            placeholder.setVisibility(View.VISIBLE);
        }
    }

    private static int calcularSampleSize(int largura, int altura) {
        int sample = 1;
        while ((largura / sample) > MAX_DIMENSAO_PX * 2 || (altura / sample) > MAX_DIMENSAO_PX * 2) {
            sample *= 2;
        }
        return sample;
    }

    private static Bitmap redimensionar(Bitmap origem) {
        int largura = origem.getWidth();
        int altura = origem.getHeight();
        if (largura <= MAX_DIMENSAO_PX && altura <= MAX_DIMENSAO_PX) {
            return origem;
        }
        float escala = Math.min((float) MAX_DIMENSAO_PX / largura, (float) MAX_DIMENSAO_PX / altura);
        int novaLargura = Math.max(1, Math.round(largura * escala));
        int novaAltura = Math.max(1, Math.round(altura * escala));
        return Bitmap.createScaledBitmap(origem, novaLargura, novaAltura, true);
    }
}
