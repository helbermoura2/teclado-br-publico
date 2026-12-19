// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
/** JNI bridge to whisper.cpp (MIT), compiled in CI as libtecladowhisper.so. */
final class WhisperNative {
    private static boolean loaded;
    private static boolean failed;
    private WhisperNative() {}
    static synchronized boolean available() {
        if (loaded) return true;
        if (failed) return false;
        try {
            System.loadLibrary("tecladowhisper");
            loaded = true;
        } catch (Throwable t) {
            failed = true;
        }
        return loaded;
    }
    /** Transcribe 16 kHz mono float PCM. Returns null on failure. Runs fully offline. */
    static native String transcribe(String modelPath, float[] pcm16k, String language, int threads);
}
