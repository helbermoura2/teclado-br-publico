// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
/**
 * One-time setup for offline dictation: microphone permission (asked only
 * here, on explicit tap) and the whisper.cpp model download/import.
 */
public final class DictationActivity extends Activity {
    private static final int REQ_MIC = 41;
    private static final int REQ_IMPORT = 42;
    private TextView status;
    private Button micButton;
    private Button modelButton;
    private Button importButton;
    private Button removeButton;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        all.setPadding(pad, pad, pad, pad);
        all.setBackgroundColor(0xff121317);
        TextView title = new TextView(this);
        title.setText("Ditado por voz offline");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        all.addView(title);
        TextView explain = new TextView(this);
        explain.setText("A fala vira texto dentro do celular, sem enviar áudio para a nuvem. "
                + "O microfone só grava enquanto você dita, e campo de senha não aceita ditado.");
        explain.setTextColor(0xffb0b3ba);
        explain.setTextSize(15);
        all.addView(explain, margins());
        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(16);
        all.addView(status, margins());
        micButton = button("Permitir microfone", v ->
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC));
        modelButton = button("Baixar modelo de voz (60 MB)", v -> download());
        importButton = button("Importar modelo ggml do aparelho", v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("*/*");
            startActivityForResult(intent, REQ_IMPORT);
        });
        removeButton = button("Remover modelo", v -> {
            DictationModel.remove(this);
            refresh();
        });
        all.addView(micButton, margins());
        all.addView(modelButton, margins());
        all.addView(importButton, margins());
        all.addView(removeButton, margins());
        setContentView(all);
        refresh();
    }
    private LinearLayout.LayoutParams margins() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(14 * getResources().getDisplayMetrics().density);
        return lp;
    }
    private Button button(String text, android.view.View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(click);
        return b;
    }
    private void refresh() {
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        boolean model = DictationModel.ready(this);
        status.setText("Microfone: " + (mic ? "permitido" : "não permitido")
                + "\nModelo de voz: " + (model ? "pronto (offline)" : "não baixado"));
        micButton.setEnabled(!mic);
        modelButton.setEnabled(!model);
        removeButton.setEnabled(model);
        if (mic && model) {
            status.append("\n\nPronto. Volte ao teclado e toque no microfone da barra.");
        }
    }
    private void download() {
        modelButton.setEnabled(false);
        status.setText("Baixando modelo…");
        new Thread(() -> {
            try {
                DictationModel.download(this, (done, total) -> runOnUiThread(() ->
                        status.setText("Baixando modelo… " + (done * 100 / total) + "%")));
                runOnUiThread(() -> {
                    Toast.makeText(this, "Modelo pronto.", Toast.LENGTH_SHORT).show();
                    refresh();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "Falhou: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    refresh();
                });
            }
        }, "dictation-download").start();
    }
    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        refresh();
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != REQ_IMPORT || result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        new Thread(() -> {
            try {
                DictationModel.importFile(this, uri);
                runOnUiThread(this::refresh);
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Falhou: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }, "dictation-import").start();
    }
}
