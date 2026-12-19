// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
/**
 * Offline dictation model (whisper.cpp ggml). Default: ggml-base-q5_1.bin
 * (59,707,625 bytes) from the official ggerganov/whisper.cpp Hugging Face
 * repo, verified by SHA-256 before use. Import of any ggml model is also
 * accepted, mirroring the GGUF slots. Audio never leaves the device; the
 * only network use is the explicit model download the user taps.
 */
final class DictationModel {
    static final String MODEL_NAME = "ggml-base-q5_1.bin";
    static final String MODEL_URL =
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/" + MODEL_NAME;
    static final long MODEL_BYTES = 59707625L;
    static final String MODEL_SHA256 =
            "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898";
    interface Progress { void on(long done, long total); }
    private DictationModel() {}
    static File file(Context c) {
        return new File(new File(c.getFilesDir(), "dictation"), MODEL_NAME);
    }
    static boolean ready(Context c) {
        File f = file(c);
        return f.isFile() && f.length() > 1024 * 1024;
    }
    static void remove(Context c) {
        File f = file(c);
        if (f.exists()) f.delete();
    }
    static void download(Context c, Progress progress) throws Exception {
        File target = file(c);
        target.getParentFile().mkdirs();
        File tmp = new File(target.getParentFile(), MODEL_NAME + ".part");
        HttpURLConnection conn = (HttpURLConnection) new URL(MODEL_URL).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(60000);
        conn.setInstanceFollowRedirects(true);
        try (InputStream in = conn.getInputStream();
             OutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[65536];
            long done = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                if (progress != null) progress.on(done, MODEL_BYTES);
            }
        } finally {
            conn.disconnect();
        }
        if (tmp.length() != MODEL_BYTES || !MODEL_SHA256.equals(sha256(tmp))) {
            tmp.delete();
            throw new IOException("Download do modelo não conferiu (tamanho ou SHA-256).");
        }
        if (!tmp.renameTo(target)) {
            tmp.delete();
            throw new IOException("Não foi possível guardar o modelo.");
        }
    }
    static void importFile(Context c, Uri uri) throws Exception {
        File target = file(c);
        target.getParentFile().mkdirs();
        File tmp = new File(target.getParentFile(), MODEL_NAME + ".part");
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(tmp)) {
            if (in == null) throw new IOException("Arquivo não abriu.");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        if (tmp.length() < 1024 * 1024) {
            tmp.delete();
            throw new IOException("Arquivo pequeno demais para ser um modelo ggml.");
        }
        if (target.exists()) target.delete();
        if (!tmp.renameTo(target)) {
            tmp.delete();
            throw new IOException("Não foi possível guardar o modelo.");
        }
    }
    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
