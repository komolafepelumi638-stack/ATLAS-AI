package com.atlas.assistant;

import android.app.*;
import android.os.*;
import android.content.*;
import android.speech.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.net.*;
import java.io.*;

public class MainActivity extends Activity {
    private EditText question;
    private TextView answer, status;
    private Button send, speak;
    private android.speech.tts.TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private static final String PREFS = "atlas_settings";
    private static final String MODEL = "openai/gpt-oss-120b";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF050B18);
        getWindow().setNavigationBarColor(0xFF050B18);
        buildScreen();
        tts = new android.speech.tts.TextToSpeech(this, result -> {
            if (result == android.speech.tts.TextToSpeech.SUCCESS)
                tts.setLanguage(java.util.Locale.US);
        });
        if (getPreferences(0).getString("groq_key", "").isEmpty()) showKeyDialog();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(22, 28, 22, 24);
        root.setBackgroundColor(0xFF050B18);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("A T L A S");
        title.setTextColor(0xFF00E5FF);
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        root.addView(title, match(64));

        TextView subtitle = new TextView(this);
        subtitle.setText("YOUR PERSONAL AI ASSISTANT");
        subtitle.setTextColor(0xFF8FAFCB);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, match(38));

        question = new EditText(this);
        question.setSingleLine(false);
        question.setMinLines(2);
        question.setTextColor(0xFFFFFFFF);
        question.setHintTextColor(0xFF8FAFCB);
        question.setHint("Ask ATLAS anything...");
        question.setPadding(14, 10, 14, 10);
        question.setBackgroundColor(0xFF14243A);
        LinearLayout.LayoutParams qp = match(-2); qp.topMargin = 18;
        root.addView(question, qp);

        send = button("SEND", 0xFF007BFF);
        root.addView(send, match(52));
        send.setOnClickListener(v -> askAtlas());

        speak = button("🎙 SPEAK TO ATLAS", 0xFF14243A);
        speak.setTextColor(0xFF00E5FF);
        LinearLayout.LayoutParams sp = match(54); sp.topMargin = 10;
        root.addView(speak, sp);
        speak.setOnClickListener(v -> startSpeech());

        status = new TextView(this);
        status.setText("ATLAS is ready. Awaiting your command...");
        status.setTextColor(0xFF8FAFCB);
        status.setTextSize(13);
        LinearLayout.LayoutParams st = match(-2); st.topMargin = 14;
        root.addView(status, st);

        answer = new TextView(this);
        answer.setTextColor(0xFF00E5FF);
        answer.setTextSize(16);
        answer.setPadding(14, 14, 14, 14);
        answer.setBackgroundColor(0xFF0D1929);
        LinearLayout.LayoutParams ap = match(-2); ap.topMargin = 8;
        root.addView(answer, ap);

        TextView heading = new TextView(this);
        heading.setText("PHONE CONTROL CENTER");
        heading.setTextColor(0xFF00E5FF);
        heading.setTextSize(18);
        heading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hp = match(58); hp.topMargin = 20;
        root.addView(heading, hp);

        addApp(root, "WHATSAPP", "com.whatsapp", 0xFF075E54);
        addApp(root, "YOUTUBE", "com.google.android.youtube", 0xFFCC0000);
        addApp(root, "INSTAGRAM", "com.instagram.android", 0xFF833AB4);
        addApp(root, "TIKTOK", "com.zhiliaoapp.musically", 0xFF222222);
        addApp(root, "CHROME", "com.android.chrome", 0xFF4285F4);
        addApp(root, "FACEBOOK", "com.facebook.katana", 0xFF1877F2);
        addApp(root, "GMAIL", "com.google.android.gm", 0xFFB23B32);
        addApp(root, "TELEGRAM", "org.telegram.messenger", 0xFF229ED9);

        Button settings = button("SETTINGS", 0xFF14243A);
        root.addView(settings, match(50));
        settings.setOnClickListener(v -> startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)));
        Button key = button("SET GROQ API KEY", 0xFF14243A);
        root.addView(key, match(50));
        key.setOnClickListener(v -> showKeyDialog());
    }

    private LinearLayout.LayoutParams match(int h) {
        return new LinearLayout.LayoutParams(-1, h);
    }
    private Button button(String text, int color) {
        Button b = new Button(this); b.setText(text); b.setTextColor(0xFFFFFFFF);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        return b;
    }
    private void addApp(LinearLayout root, String label, String pkg, int color) {
        Button b = button(label, color);
        LinearLayout.LayoutParams p = match(50); p.topMargin = 5;
        root.addView(b, p);
        b.setOnClickListener(v -> {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) startActivity(launch);
            else Toast.makeText(this, label + " is not installed.", Toast.LENGTH_SHORT).show();
        });
    }

    private void showKeyDialog() {
        EditText input = new EditText(this);
        input.setHint("Paste your Groq API key here");
        input.setInputType( android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this).setTitle("Connect ATLAS to Groq")
            .setMessage("Your key is stored on this device. Do not share it.")
            .setView(input)
            .setPositiveButton("SAVE", (d, w) -> {
                String k = input.getText().toString().trim();
                if (!k.isEmpty()) getPreferences(0).edit().putString("groq_key", k).apply();
            })
            .setNegativeButton("LATER", null).show();
    }

    private void askAtlas() {
        String q = question.getText().toString().trim();
        if (q.isEmpty()) { question.setError("Type a question first"); return; }
        String key = getPreferences(0).getString("groq_key", "");
        if (key.isEmpty()) { showKeyDialog(); return; }
        send.setEnabled(false); status.setText("ATLAS is thinking...");
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
            .hideSoftInputFromWindow(question.getWindowToken(), 0);

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.groq.com/openai/v1/chat/completions");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST"); conn.setConnectTimeout(20000);
                conn.setReadTimeout(30000); conn.setDoOutput(true);
                conn.setRequestProperty("Authorization", "Bearer " + key);
                conn.setRequestProperty("Content-Type", "application/json");
                JSONObject body = new JSONObject();
                body.put("model", MODEL);
                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "system")
                    .put("content", "You are ATLAS, a helpful personal AI assistant. Be clear, friendly, and concise."));
                messages.put(new JSONObject().put("role", "user").put("content", q));
                body.put("messages", messages);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes("UTF-8"));
                }
                int code = conn.getResponseCode();
                InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
                if (stream == null) throw new IOException("No response was received from Groq.");
                StringBuilder result = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, "UTF-8"))) {
                    String line;
                    while ((line = br.readLine()) != null) result.append(line);
                }
                JSONObject json = new JSONObject(result.toString());
                if (code < 200 || code >= 300) {
                    JSONObject error = json.optJSONObject("error");
                    String message = error == null ? result.toString()
                        : error.optString("message", result.toString());
                    throw new IOException("Groq error (" + code + "): " + message);
                }
                String output = json.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content");
                final String reply = output;
                runOnUiThread(() -> {
                    answer.setText(reply); status.setText("ATLAS is online.");
                    send.setEnabled(true);
                    if (tts != null) tts.speak(reply, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "atlas_reply");
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "Connection failed" : e.getMessage();
                runOnUiThread(() -> { answer.setText("I couldn't connect: " + msg); status.setText("Check your internet and API key."); send.setEnabled(true); });
            } finally { if (conn != null) conn.disconnect(); }
        }).start();
    }

    private void startSpeech() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition is unavailable on this device.", Toast.LENGTH_LONG).show(); return;
        }
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 77); return;
        }
        if (recognizer != null) recognizer.destroy();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle p) { status.setText("Listening..."); }
            public void onResults(Bundle r) {
                java.util.ArrayList<String> words = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (words != null && !words.isEmpty()) { question.setText(words.get(0)); askAtlas(); }
            }
            public void onError(int e) { status.setText("Voice input ended. Tap SPEAK to try again."); }
            public void onBeginningOfSpeech() {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() {}
            public void onEvent(int a, Bundle b) {}
            public void onPartialResults(Bundle b) {}
            public void onRmsChanged(float v) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
        recognizer.startListening(i);
    }

    @Override public void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
