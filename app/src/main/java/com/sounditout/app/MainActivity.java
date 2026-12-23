package com.sounditout.app;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.util.Locale;

/**
 * Shows the phonics app (assets/index.html) and gives it two things a WebView lacks:
 * the phone's text-to-speech voice, and recording/playback of the letter sounds.
 */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
    private WebView web;
    private TextToSpeech tts;
    private volatile boolean ttsReady = false;
    private MediaRecorder recorder;
    private MediaPlayer player;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tts = new TextToSpeech(this, this);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new TtsBridge(), "AndroidTTS");
        web.addJavascriptInterface(new RecBridge(), "AndroidRec");
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) return;
        int r = tts.setLanguage(Locale.UK);
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.US);
        }
        ttsReady = true;
    }

    private class TtsBridge {
        @JavascriptInterface
        public void speak(String text, float rate) {
            if (!ttsReady || text == null) return;
            tts.setSpeechRate(rate > 0 ? rate : 0.8f);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "phonics");
        }

        @JavascriptInterface
        public void stop() {
            if (ttsReady) tts.stop();
        }
    }

    /** One recording per sound, kept in the app's private storage as sounds/<name>.m4a. */
    private File soundFile(String key) {
        String safe = key == null ? "" : key.replaceAll("[^A-Za-z0-9]", "");
        File dir = new File(getFilesDir(), "sounds");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, safe + ".m4a");
    }

    private void stopRecording() {
        if (recorder == null) return;
        try { recorder.stop(); } catch (RuntimeException ignored) { }
        recorder.release();
        recorder = null;
    }

    private void stopPlaying() {
        if (player == null) return;
        try { player.stop(); } catch (RuntimeException ignored) { }
        player.release();
        player = null;
    }

    private class RecBridge {
        @JavascriptInterface
        public boolean has(String key) {
            File f = soundFile(key);
            return f.exists() && f.length() > 0;
        }

        /** Returns false when the microphone permission still has to be granted. */
        @JavascriptInterface
        public boolean start(final String key) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1));
                return false;
            }
            runOnUiThread(() -> {
                stopPlaying();
                stopRecording();
                try {
                    MediaRecorder r = new MediaRecorder();
                    r.setAudioSource(MediaRecorder.AudioSource.MIC);
                    r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                    r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                    r.setAudioEncodingBitRate(96000);
                    r.setAudioSamplingRate(44100);
                    r.setOutputFile(soundFile(key).getAbsolutePath());
                    r.prepare();
                    r.start();
                    recorder = r;
                } catch (Exception e) {
                    recorder = null;
                }
            });
            return true;
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(MainActivity.this::stopRecording);
        }

        @JavascriptInterface
        public void play(final String key) {
            runOnUiThread(() -> {
                stopPlaying();
                File f = soundFile(key);
                if (!f.exists()) return;
                try {
                    MediaPlayer p = new MediaPlayer();
                    p.setDataSource(f.getAbsolutePath());
                    p.setOnCompletionListener(mp -> { mp.release(); if (player == mp) player = null; });
                    p.prepare();
                    p.start();
                    player = p;
                } catch (Exception e) {
                    player = null;
                }
            });
        }
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript(
            "(function(){var s=document.querySelector('.screen.on');"
                + "if(s&&s.id==='rec'){go('parent');return true}"
                + "if(s&&s.id!=='home'){go('home');return true}return false})()",
            value -> { if (!"true".equals(value)) finish(); });
    }

    @Override
    protected void onDestroy() {
        stopRecording();
        stopPlaying();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
