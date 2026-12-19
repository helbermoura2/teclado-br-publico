// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import helium314.keyboard.latin.LatinIME;
import java.util.ArrayList;
import java.util.List;
/**
 * Offline dictation overlay inside the IME window. The toolbar microphone
 * (VOICE_INPUT) opens it; audio is recorded only while it is visible and
 * recording, transcribed on-device by whisper.cpp, and never sent anywhere.
 */
public final class DictationPanel {
    private static DictationPanel active;
    private static final int SAMPLE_RATE = 16000;
    private static final int MAX_SECONDS = 60;
    private static final long SILENCE_STOP_MS = 1600;

    public static void toggle(LatinIME ime) {
        if (active != null) { active.close(); return; }
        EditorInfo info = ime.getCurrentInputEditorInfo();
        if (info == null) return;
        if (DictationText.isProtected(info.inputType)) {
            Toast.makeText(ime, "Ditado desativado em campo protegido.", Toast.LENGTH_SHORT).show();
            return;
        }
        View view = ime.getTecladoInputView();
        if (!(view instanceof FrameLayout)) return;
        WritingPanel.dismiss();
        active = new DictationPanel(ime, (FrameLayout) view);
        active.show();
    }
    public static void dismiss() {
        if (active != null) active.close();
    }
    public static boolean isActive() { return active != null; }

    private final LatinIME ime;
    private final FrameLayout root;
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout bar;
    private TextView status;
    private TextView action;
    private volatile boolean recording;
    private volatile boolean closed;
    private Thread worker;
    private long startedAt;

    private DictationPanel(LatinIME ime, FrameLayout root) {
        this.ime = ime;
        this.root = root;
    }
    private int dp(int n) {
        return Math.round(n * ime.getResources().getDisplayMetrics().density);
    }
    private void show() {
        bar = new LinearLayout(ime);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(10), dp(8), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xf21b1d25);
        bg.setCornerRadius(dp(18));
        bar.setBackground(bg);
        bar.setElevation(dp(16));
        status = new TextView(ime);
        status.setTextColor(Color.WHITE);
        status.setTextSize(15);
        action = new TextView(ime);
        action.setTextColor(0xff8ab4f8);
        action.setTextSize(15);
        action.setPadding(dp(14), dp(8), dp(14), dp(8));
        TextView cancel = new TextView(ime);
        cancel.setText("✕");
        cancel.setTextColor(0xffb0b3ba);
        cancel.setTextSize(16);
        cancel.setPadding(dp(12), dp(8), dp(12), dp(8));
        cancel.setOnClickListener(v -> close());
        bar.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(action);
        bar.addView(cancel);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(dp(10), 0, dp(10), dp(10));
        root.addView(bar, lp);
        refresh();
    }
    private boolean hasPermission() {
        return ime.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }
    private void refresh() {
        if (closed) return;
        if (!hasPermission()) {
            status.setText("Ditado offline precisa do microfone.");
            action.setText("Permitir");
            action.setOnClickListener(v -> openSetup());
        } else if (!DictationModel.ready(ime)) {
            status.setText("Baixe o modelo de voz (60 MB, uma vez).");
            action.setText("Baixar");
            action.setOnClickListener(v -> openSetup());
        } else if (!WhisperNative.available()) {
            status.setText("Motor de voz indisponível neste aparelho.");
            action.setText("");
            action.setOnClickListener(null);
        } else {
            startRecording();
        }
    }
    private void openSetup() {
        Intent intent = new Intent(ime, DictationActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ime.startActivity(intent);
        close();
    }
    private void startRecording() {
        status.setText("🎙 Ouvindo… toque em Parar ao terminar.");
        action.setText("Parar");
        action.setOnClickListener(v -> stopAndTranscribe());
        recording = true;
        startedAt = System.currentTimeMillis();
        worker = new Thread(this::recordLoop, "dictation-record");
        worker.start();
    }
    private void recordLoop() {
        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord recorder = null;
        List<Float> samples = new ArrayList<>();
        try {
            recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, SAMPLE_RATE));
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                fail("Microfone não abriu.");
                return;
            }
            recorder.startRecording();
            short[] buf = new short[SAMPLE_RATE / 10];
            long lastVoice = System.currentTimeMillis();
            boolean heardVoice = false;
            while (recording && !closed) {
                int n = recorder.read(buf, 0, buf.length);
                if (n <= 0) continue;
                double sum = 0;
                for (int i = 0; i < n; i++) {
                    float f = buf[i] / 32768f;
                    samples.add(f);
                    sum += f * f;
                }
                double rms = Math.sqrt(sum / n);
                long now = System.currentTimeMillis();
                if (rms > 0.012) { heardVoice = true; lastVoice = now; }
                if (now - startedAt > MAX_SECONDS * 1000L) break;
                if (heardVoice && now - lastVoice > SILENCE_STOP_MS) break;
            }
        } catch (Throwable t) {
            fail("Gravação interrompida.");
            return;
        } finally {
            if (recorder != null) {
                try { recorder.stop(); } catch (Throwable ignored) {}
                recorder.release();
            }
        }
        if (closed) return;
        if (samples.size() < SAMPLE_RATE / 2) {
            fail("Não ouvi nada. Toque no microfone e tente de novo.");
            return;
        }
        main.post(() -> {
            if (closed) return;
            status.setText("Transcrevendo no aparelho…");
            action.setText("");
            action.setOnClickListener(null);
        });
        float[] pcm = new float[samples.size()];
        for (int i = 0; i < pcm.length; i++) pcm[i] = samples.get(i);
        String text = null;
        try {
            int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() - 1));
            text = WhisperNative.transcribe(
                    DictationModel.file(ime).getAbsolutePath(), pcm, "pt", threads);
        } catch (Throwable ignored) {}
        String cleaned = DictationText.clean(text);
        main.post(() -> {
            if (closed) return;
            if (cleaned.isEmpty()) {
                fail("Não entendi. Fale mais perto do celular.");
                return;
            }
            InputConnection ic = ime.getCurrentInputConnection();
            if (ic != null) {
                CharSequence before = ic.getTextBeforeCursor(2, 0);
                ic.commitText(DictationText.commitText(cleaned, before), 1);
            }
            close();
        });
    }
    private void stopAndTranscribe() {
        recording = false;
        status.setText("Transcrevendo no aparelho…");
        action.setText("");
        action.setOnClickListener(null);
    }
    private void fail(String message) {
        main.post(() -> {
            if (closed) return;
            Toast.makeText(ime, message, Toast.LENGTH_LONG).show();
            close();
        });
    }
    private void close() {
        closed = true;
        recording = false;
        if (active == this) active = null;
        if (bar != null && bar.getParent() == root) root.removeView(bar);
    }
}
