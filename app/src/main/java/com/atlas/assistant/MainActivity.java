package com.atlas.assistant;

import android.app.*;
import android.os.*;
import android.content.*;
import android.speech.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.speech.tts.UtteranceProgressListener;
import org.json.*;
import java.net.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private EditText question;
    private TextView answer, status;
    private Button send, speak;
    private android.speech.tts.TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private boolean ttsReady;
    private boolean exitPending;
    private String pendingSpeech;
    private String pendingUtteranceId;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final String PREFS = "atlas_settings";
    private static final String MODEL = "openai/gpt-oss-120b";
    private static final String EXIT_UTTERANCE_ID = "atlas_exit";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF050B18);
        getWindow().setNavigationBarColor(0xFF050B18);
        buildScreen();
        tts = new android.speech.tts.TextToSpeech(this, result -> {
            if (result == android.speech.tts.TextToSpeech.SUCCESS) {
                ttsReady = true;
                tts.setLanguage(java.util.Locale.US);
                if (pendingSpeech != null) {
                    String text = pendingSpeech;
                    String utteranceId = pendingUtteranceId;
                    pendingSpeech = null;
                    pendingUtteranceId = null;
                    speakResponse(text, utteranceId);
                }
            } else if (exitPending) {
                handler.postDelayed(this::finish, 1000);
            }
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) {}
            @Override public void onDone(String utteranceId) {
                if (EXIT_UTTERANCE_ID.equals(utteranceId)) {
                    runOnUiThread(MainActivity.this::finish);
                }
            }
            @Override public void onError(String utteranceId) {
                if (EXIT_UTTERANCE_ID.equals(utteranceId)) {
                    runOnUiThread(MainActivity.this::finish);
                }
            }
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
        status.setText("Ready when you are, Boss.");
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
        settings.setOnClickListener(v -> openSettings());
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
            if (launchInstalledApp(pkg)) {
                respondToBoss("Opening " + label + " for you, Boss.");
            } else {
                respondToBoss(label + " is not installed, Boss.");
            }
        });
    }

    private void showKeyDialog() {
        EditText input = new EditText(this);
        input.setHint("Paste your Groq API key here");
        input.setInputType( android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this).setTitle("Connect ATLAS to Groq")
            .setMessage("Your key is stored on this device. Do not share it, Boss.")
            .setView(input)
            .setPositiveButton("SAVE", (d, w) -> {
                String k = input.getText().toString().trim();
                if (!k.isEmpty()) getPreferences(0).edit().putString("groq_key", k).apply();
            })
            .setNegativeButton("LATER", null).show();
    }

    private void askAtlas() {
        String q = question.getText().toString().trim();
        if (q.isEmpty()) { question.setError("Type a question first, Boss."); return; }
        String command = normalizeCommand(q);
        if (handleLocalCommand(command)) return;
        boolean meaningRequest = isMeaningRequest(stripWakeWord(command));

        String key = getPreferences(0).getString("groq_key", "");
        if (key.isEmpty()) {
            status.setText("Add your Groq API key to ask online questions, Boss.");
            showKeyDialog();
            return;
        }
        send.setEnabled(false); status.setText("ATLAS is thinking, Boss...");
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
                    .put("content", "You are ATLAS, a JARVIS-like personal AI assistant created by Boss. "
                        + "Boss is your primary user. Always address the user as Boss naturally. "
                        + "Be clear, polished, friendly, and concise."
                        + (meaningRequest ? " Explain the requested word or phrase and its meaning simply." : "")));
                String prompt = meaningRequest
                    ? "Explain the meaning of this word or phrase: " + extractMeaningTarget(q)
                    : q;
                messages.put(new JSONObject().put("role", "user").put("content", prompt));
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
                    if (isFinishing() || isDestroyed()) return;
                    respondToBoss(reply);
                    status.setText("ATLAS is online, Boss.");
                    send.setEnabled(true);
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "the connection failed" : e.getMessage();
                String reply = "I couldn't connect to Groq, Boss. " + msg;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    respondToBoss(reply);
                    status.setText("Check your internet and API key, Boss.");
                    send.setEnabled(true);
                });
            } finally { if (conn != null) conn.disconnect(); }
        }).start();
    }

    private boolean handleLocalCommand(String command) {
        String request = stripWakeWord(command);
        if (isExitCommand(request)) {
            exitPending = true;
            respondToBoss("Understood, Boss. ATLAS is shutting down.", EXIT_UTTERANCE_ID);
            handler.postDelayed(() -> {
                if (exitPending) finish();
            }, 10000);
            return true;
        }

        if (request.contains("time") && request.contains("date")
                && hasQuestionLead(request)) {
            respondToBoss("It is " + currentTime() + ", Boss. Today is " + currentDate() + ", Boss.");
            return true;
        }
        if (isTimeRequest(request)) {
            respondToBoss("The time is " + currentTime() + ", Boss.");
            return true;
        }
        if (isDateRequest(request)) {
            respondToBoss("Today is " + currentDate() + ", Boss.");
            return true;
        }

        String greeting = greetingFor(request);
        if (greeting != null) {
            respondToBoss(greeting);
            return true;
        }

        if (isIdentityRequest(request)) {
            respondToBoss(identityResponse(request));
            return true;
        }
        if (request.equals("help") || request.equals("commands")
                || request.equals("what can you do")) {
            respondToBoss("Of course, Boss. I can tell you the local time and date, respond to "
                + "greetings, explain words using Groq, and answer general questions online. "
                + "Say open Google, YouTube, Chrome, WhatsApp, Facebook, Instagram, TikTok, "
                + "Gmail, Telegram, or settings to launch them. Say exit or quit to close ATLAS.");
            return true;
        }

        if (request.equals("settings") || request.equals("open settings")
                || request.equals("open phone settings") || request.equals("launch settings")) {
            openSettings();
            return true;
        }

        String app = appShortcutFor(request);
        if (app != null) {
            openShortcut(app);
            return true;
        }
        return false;
    }

    private String normalizeCommand(String text) {
        return text.toLowerCase(Locale.US).replace("'", "").replace("’", "")
            .replaceAll("[^a-z0-9]+", " ").trim().replaceAll("\\s+", " ");
    }

    private String stripWakeWord(String command) {
        if (command.startsWith("hey atlas ")) return command.substring(10).trim();
        if (command.startsWith("atlas ")) return command.substring(6).trim();
        if (command.endsWith(" atlas")) return command.substring(0, command.length() - 6).trim();
        return command;
    }

    private boolean hasQuestionLead(String command) {
        return command.startsWith("what ") || command.startsWith("whats ")
            || command.startsWith("tell me ") || command.startsWith("current ");
    }

    private boolean isTimeRequest(String command) {
        return command.equals("time") || command.equals("current time")
            || command.equals("time now") || command.equals("tell me the time")
            || command.equals("tell me time") || command.equals("what time is it")
            || command.equals("what is the time") || command.equals("whats the time")
            || command.equals("what time") || command.equals("time please")
            || command.equals("what is the current time")
            || (command.contains("time") && hasQuestionLead(command)
                && !command.contains("date"));
    }

    private boolean isDateRequest(String command) {
        return command.equals("date") || command.equals("today date")
            || command.equals("todays date") || command.equals("current date")
            || command.equals("tell me the date") || command.equals("tell me date")
            || command.equals("whats todays date") || command.equals("what is todays date")
            || command.equals("what is the date today") || command.equals("what day is it")
            || command.equals("what is the day") || command.equals("what day is today")
            || (command.contains("date") && hasQuestionLead(command)
                && !command.contains("time"));
    }

    private String currentTime() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US));
        }
        return new SimpleDateFormat("h:mm a", Locale.US).format(Calendar.getInstance().getTime());
    }

    private String currentDate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH));
        }
        return new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH)
            .format(Calendar.getInstance().getTime());
    }

    private String greetingFor(String command) {
        switch (command) {
            case "hi":
            case "hello":
            case "hey":
                return "Hello, Boss. ATLAS is ready to assist.";
            case "good morning":
                return "Good morning, Boss. ATLAS is ready to assist.";
            case "good afternoon":
                return "Good afternoon, Boss. ATLAS is ready to assist.";
            case "good evening":
                return "Good evening, Boss. ATLAS is ready to assist.";
            default:
                return null;
        }
    }

    private boolean isIdentityRequest(String command) {
        return command.equals("who are you") || command.equals("what is your name")
            || command.equals("whats your name") || command.equals("who created you")
            || command.equals("who is your boss") || command.equals("how are you")
            || command.equals("status") || command.equals("system status");
    }

    private String identityResponse(String command) {
        switch (command) {
            case "who are you":
            case "what is your name":
            case "whats your name":
                return "I am ATLAS, Boss, your personal AI assistant. I was created by you.";
            case "who created you":
                return "You created me, Boss. I am ATLAS, your personal AI assistant.";
            case "who is your boss":
                return "You are, Boss. I am ATLAS, here to assist you.";
            case "how are you":
                return "All systems are ready, Boss. How may I assist you?";
            default:
                return "ATLAS is operational, Boss. Local commands, voice input, and app shortcuts "
                    + "are ready. Groq handles general questions when internet access is available.";
        }
    }

    private boolean isMeaningRequest(String command) {
        return command.startsWith("what is the meaning of ")
            || command.startsWith("whats the meaning of ")
            || command.startsWith("what is meaning of ")
            || command.startsWith("meaning of ");
    }

    private String extractMeaningTarget(String questionText) {
        String target = questionText.replaceFirst(
            "(?i)^\\s*(?:hey\\s+)?(?:atlas[,:]?\\s+)?(?:what\\s+is\\s+the\\s+meaning\\s+of|what['’]?s\\s+the\\s+meaning\\s+of|what\\s+is\\s+meaning\\s+of|meaning\\s+of)\\s*",
            "");
        target = target.replaceFirst("[?!.]+\\s*$", "").trim();
        return target.isEmpty() ? questionText : target;
    }

    private boolean isExitCommand(String command) {
        return command.equals("exit") || command.equals("quit")
            || command.equals("exit atlas") || command.equals("quit atlas")
            || command.equals("close atlas") || command.equals("close app")
            || command.equals("shutdown") || command.equals("shut down");
    }

    private String appShortcutFor(String command) {
        String appName = command.replaceFirst("^(?:open|launch|start)\\s+", "")
            .replaceFirst("\\s+please$", "").trim();
        if (appName.equals(command)) return null;
        if (appName.equals("google") || appName.equals("google search")) return "Google";
        if (appName.equals("youtube")) return "YouTube";
        if (appName.equals("chrome") || appName.equals("browser")
                || appName.equals("chrome browser") || appName.equals("web browser")) return "Chrome";
        if (appName.equals("whatsapp")) return "WhatsApp";
        if (appName.equals("facebook")) return "Facebook";
        if (appName.equals("instagram")) return "Instagram";
        if (appName.equals("tiktok") || appName.equals("tik tok")) return "TikTok";
        if (appName.equals("gmail") || appName.equals("email")) return "Gmail";
        if (appName.equals("telegram")) return "Telegram";
        return null;
    }

    private void openShortcut(String app) {
        if (app.equals("Google")) {
            openWebPage("https://www.google.com", "Google");
            return;
        }
        if (app.equals("Chrome")) {
            if (!launchInstalledApp("com.android.chrome")) {
                openWebPage("https://www.google.com", "browser");
            } else {
                respondToBoss("Opening Chrome for you, Boss.");
            }
            return;
        }
        String packageName;
        switch (app) {
            case "YouTube": packageName = "com.google.android.youtube"; break;
            case "WhatsApp": packageName = "com.whatsapp"; break;
            case "Facebook": packageName = "com.facebook.katana"; break;
            case "Instagram": packageName = "com.instagram.android"; break;
            case "TikTok": packageName = "com.zhiliaoapp.musically"; break;
            case "Gmail": packageName = "com.google.android.gm"; break;
            case "Telegram": packageName = "org.telegram.messenger"; break;
            default: return;
        }
        if (launchInstalledApp(packageName)) {
            respondToBoss("Opening " + app + " for you, Boss.");
        } else {
            respondToBoss(app + " is not installed, Boss.");
        }
    }

    private boolean launchInstalledApp(String packageName) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch == null) return false;
        try {
            startActivity(launch);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    private void openWebPage(String url, String label) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            respondToBoss("Opening " + label + " for you, Boss.");
        } catch (ActivityNotFoundException e) {
            respondToBoss("I couldn't open " + label + " because no browser is available, Boss.");
        }
    }

    private void openSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
            respondToBoss("Opening settings for you, Boss.");
        } catch (ActivityNotFoundException e) {
            respondToBoss("I couldn't open settings, Boss.");
        }
    }

    private void respondToBoss(String response) {
        respondToBoss(response, "atlas_reply");
    }

    private void respondToBoss(String response, String utteranceId) {
        String addressedResponse = response.matches("(?is).*\\bboss\\b.*")
            ? response : "Boss, " + response;
        answer.setText(addressedResponse);
        speakResponse(addressedResponse, utteranceId);
    }

    private void speakResponse(String response, String utteranceId) {
        if (tts == null || !ttsReady) {
            pendingSpeech = response;
            pendingUtteranceId = utteranceId;
            return;
        }
        tts.speak(response, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, utteranceId);
    }

    private void startSpeech() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition is unavailable on this device, Boss.", Toast.LENGTH_LONG).show(); return;
        }
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            status.setText("Microphone permission requested, Boss.");
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 77); return;
        }
        if (recognizer != null) recognizer.destroy();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle p) { status.setText("Listening, Boss..."); }
            public void onResults(Bundle r) {
                java.util.ArrayList<String> words = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (words != null && !words.isEmpty()) { question.setText(words.get(0)); askAtlas(); }
            }
            public void onError(int e) { status.setText("Voice input ended, Boss. Tap SPEAK to try again."); }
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
        try {
            recognizer.startListening(i);
        } catch (RuntimeException e) {
            recognizer.destroy();
            recognizer = null;
            status.setText("I couldn't start voice input, Boss. Please try again.");
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 77) {
            if (grantResults.length > 0
                    && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                startSpeech();
            } else {
                status.setText("Microphone permission is needed for voice input, Boss.");
            }
        }
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
