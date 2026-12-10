package pt.ubi.di.pdm.vital.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.UUID;

/**
 * Gestão local (offline-first) das fotos de medicamentos e contactos de emergência.
 * Todas as imagens ficam comprimidas (máx. 800 px, JPEG) em {@code filesDir/fotos/}.
 */
public final class FotosUtil {

    private static final String TAG = "FotosUtil";
    private static final String PASTA_FOTOS = "fotos";
    private static final int MAX_DIMENSAO_PX = 800;
    private static final int QUALIDADE_JPEG = 85;
    private static final int MAX_CACHE_KB = Math.min(4 * 1024,
            (int) (Runtime.getRuntime().maxMemory() / 1024L / 16L));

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

    /** Redimensiona e comprime no próprio ficheiro uma foto tirada pela câmara. */
    public static boolean comprimirFicheiro(File ficheiro) {
        if (ficheiro == null || !ficheiro.exists()) {
            return false;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(ficheiro.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return false;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = calcularSampleSize(bounds.outWidth, bounds.outHeight);
            Bitmap original = BitmapFactory.decodeFile(ficheiro.getAbsolutePath(), opts);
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

    /** Apaga um ficheiro de foto local se existir e invalida a respetiva cache. */
    public static void apagarFoto(String caminho) {
        if (caminho == null || caminho.trim().isEmpty()) {
            return;
        }
        try {
            File f = new File(caminho);
            CACHE.remove(chaveCache(caminho, f.lastModified()));
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        } catch (Exception e) {
            Log.w(TAG, "Não foi possível apagar foto antiga: " + caminho, e);
        }
    }

    /** Carrega a foto local (usando cache em memória) para o ImageView. */
    public static boolean mostrarFoto(ImageView imageView, String caminho) {
        if (imageView == null || caminho == null || caminho.trim().isEmpty()) {
            return false;
        }
        File ficheiro = new File(caminho);
        if (!ficheiro.exists()) {
            return false;
        }
        try {
            String chave = chaveCache(caminho, ficheiro.lastModified());
            Bitmap bmp = CACHE.get(chave);
            if (bmp == null || bmp.isRecycled()) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(caminho, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    return false;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = calcularSampleSize(bounds.outWidth, bounds.outHeight);
                bmp = BitmapFactory.decodeFile(caminho, opts);
                if (bmp == null) {
                    return false;
                }
                CACHE.put(chave, bmp);
            }
            imageView.setImageBitmap(bmp);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Falha ao mostrar foto: " + caminho, e);
            return false;
        }
    }

    private static String chaveCache(String caminho, long modificadoEm) {
        return caminho + ":" + modificadoEm;
    }

    /** Mostra a foto no ImageView ou, na sua ausência, mantém o placeholder visível. */
    public static void mostrarFotoOuPlaceholder(ImageView imageView, View placeholder, String caminho) {
        if (mostrarFoto(imageView, caminho)) {
            imageView.setVisibility(View.VISIBLE);
            if (placeholder != null) {
                placeholder.setVisibility(View.GONE);
            }
        } else {
            if (imageView != null) {
                imageView.setImageDrawable(null);
                imageView.setVisibility(View.GONE);
            }
            if (placeholder != null) {
                placeholder.setVisibility(View.VISIBLE);
            }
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
