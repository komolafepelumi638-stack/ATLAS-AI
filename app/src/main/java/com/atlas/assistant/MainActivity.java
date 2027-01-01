package com.atlas.assistant;

import android.app.*;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.StatFs;
import android.provider.MediaStore;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.provider.ContactsContract;
import android.speech.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.hardware.camera2.CameraManager;
import android.speech.tts.UtteranceProgressListener;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import org.json.*;
import java.net.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Collections;
import android.database.Cursor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.security.GeneralSecurityException;

public class MainActivity extends Activity {
    private EditText question;
    private TextView answer, status, clockText, dateText;
    private Button send, speak;
    private android.speech.tts.TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private AnimatorSet micPulse;
    private boolean ttsReady;
    private boolean exitPending;
    private String pendingSpeech;
    private String pendingUtteranceId;
    private String pendingReminderText;
    private long pendingReminderAt;
    private boolean pendingTorchEnabled;
    private boolean tiktokInstalledButUnavailable;
    private String pendingContactCall;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<JSONObject> conversationHistory = new ArrayList<>();
    private final Runnable clockUpdater = new Runnable() {
        @Override public void run() {
            if (clockText == null || dateText == null) return;
            clockText.setText(currentTime());
            dateText.setText(currentDate());
            handler.postDelayed(this, 1000);
        }
    };
    private static final String PREFS = "atlas_settings";
    private static final String MODEL = "openai/gpt-oss-120b";
    private static final String EXIT_UTTERANCE_ID = "atlas_exit";
    private static final int MAX_HISTORY_MESSAGES = 10;
    private static final int REQUEST_MICROPHONE = 77;
    private static final int REQUEST_CAMERA = 78;
    private static final int REQUEST_NOTIFICATIONS = 79;
    private static final int REQUEST_VOICE_NOTIFICATION = 80;
    private static final int REQUEST_CONTACTS = 81;
    private static final int VOICE_NOTIFICATION_ID = 8001;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF050B18);
        getWindow().setNavigationBarColor(0xFF050B18);
        if (this instanceof VoiceActivationActivity) {
            buildVoiceScreen();
        } else {
            buildScreen();
        }
        migrateLegacyGroqApiKey();
        handler.post(clockUpdater);
        tts = new android.speech.tts.TextToSpeech(this, result -> {
            if (result == android.speech.tts.TextToSpeech.SUCCESS) {
                int languageResult = tts.setLanguage(Locale.US);
                tts.setSpeechRate(0.94f);
                tts.setPitch(0.9f);
                ttsReady = languageResult != android.speech.tts.TextToSpeech.LANG_MISSING_DATA
                    && languageResult != android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED;
                if (!ttsReady) {
                    status.setText("Speech output is unavailable, Boss.");
                } else if (pendingSpeech != null) {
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
            @Override public void onStart(String utteranceId) {
                runOnUiThread(() -> status.setText("ATLAS is speaking, Boss..."));
            }
            @Override public void onDone(String utteranceId) {
                runOnUiThread(() -> status.setText("ATLAS is ready, Boss."));
                if (EXIT_UTTERANCE_ID.equals(utteranceId)) {
                    runOnUiThread(MainActivity.this::finish);
                }
            }
            @Override public void onError(String utteranceId) {
                runOnUiThread(() -> status.setText("Speech output is unavailable, Boss."));
                if (EXIT_UTTERANCE_ID.equals(utteranceId)) {
                    runOnUiThread(MainActivity.this::finish);
                }
            }
        });
        maybeStartVoiceFromIntent();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        maybeStartVoiceFromIntent();
    }

    private void maybeStartVoiceFromIntent() {
        if (!(this instanceof VoiceActivationActivity)) return;
        status.setText("Starting voice input, Boss...");
        handler.postDelayed(this::startSpeech, 350);
    }

    private void buildScreen() {
        setContentView(R.layout.activity_main);
        question = findViewById(R.id.question_input);
        answer = findViewById(R.id.answer_text);
        status = findViewById(R.id.status_text);
        clockText = findViewById(R.id.clock_text);
        dateText = findViewById(R.id.date_text);
        send = findViewById(R.id.ask_button);
        speak = findViewById(R.id.microphone_button);
        Button key = findViewById(R.id.api_key_button);
        Button notificationShortcut = findViewById(R.id.voice_notification_button);
        GridLayout shortcuts = findViewById(R.id.shortcuts_grid);

        send.setOnClickListener(v -> askAtlas());
        speak.setOnClickListener(v -> startSpeech());
        key.setOnClickListener(v -> showKeyDialog());
        notificationShortcut.setOnClickListener(v -> addVoiceNotificationShortcut());

        addApp(shortcuts, "Google", "com.google.android.googlequicksearchbox", "G", 0xFF63A9FF);
        addApp(shortcuts, "YouTube", "com.google.android.youtube", "▶", 0xFFFF6068);
        addApp(shortcuts, "Chrome", "com.android.chrome", "◉", 0xFF63D8C8);
        addApp(shortcuts, "WhatsApp", "com.whatsapp", "W", 0xFF5BE59A);
        addApp(shortcuts, "Facebook", "com.facebook.katana", "f", 0xFF6FA8FF);
        addApp(shortcuts, "Instagram", "com.instagram.android", "◎", 0xFFE78BFF);
        addApp(shortcuts, "TikTok", "com.zhiliaoapp.musically", "♪", 0xFF64F3E9);
        addApp(shortcuts, "Gmail", "com.google.android.gm", "M", 0xFFFF8175);
        addApp(shortcuts, "Telegram", "org.telegram.messenger", "➤", 0xFF67C6FF);
        addApp(shortcuts, "Settings", null, "⚙", 0xFFB4C7E8);
    }

    private void buildVoiceScreen() {
        setContentView(R.layout.activity_voice_activation);
        question = findViewById(R.id.question_input);
        answer = findViewById(R.id.answer_text);
        status = findViewById(R.id.status_text);
        send = findViewById(R.id.ask_button);
        speak = findViewById(R.id.microphone_button);
        speak.setOnClickListener(v -> startSpeech());
        send.setOnClickListener(v -> askAtlas());
        findViewById(R.id.voice_done_button).setOnClickListener(v -> finish());
    }

    private void addApp(GridLayout grid, String label, String packageName, String icon, int accent) {
        Button button = new Button(this);
        button.setText(icon + "\n" + label);
        button.setTextColor(accent);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(4), dp(6), dp(4), dp(6));
        button.setContentDescription("Open " + label);

        int translucentAccent = Color.argb(68, Color.red(accent), Color.green(accent), Color.blue(accent));
        GradientDrawable tile = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{translucentAccent, Color.argb(210, 10, 25, 50)});
        tile.setCornerRadius(dp(16));
        tile.setStroke(dp(1), Color.argb(170, Color.red(accent), Color.green(accent), Color.blue(accent)));
        button.setBackground(new RippleDrawable(
            ColorStateList.valueOf(Color.argb(76, Color.red(accent), Color.green(accent), Color.blue(accent))),
            tile, null));
        button.setElevation(dp(2));

        GridLayout.Spec row = GridLayout.spec(GridLayout.UNDEFINED);
        GridLayout.Spec column = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(row, column);
        params.width = 0;
        params.height = dp(76);
        params.setMargins(dp(4), dp(4), dp(4), dp(4));
        grid.addView(button, params);

        button.setOnClickListener(v -> {
            if ("Settings".equals(label)) {
                openSettings();
            } else if ("Google".equals(label)) {
                openGoogle();
            } else if ("Chrome".equals(label)) {
                openChrome();
            } else if ("TikTok".equals(label)) {
                openTikTok();
            } else if (packageName != null && launchInstalledApp(packageName)) {
                respondToBoss("Opening " + label + " for you, Boss.");
            } else {
                respondToBoss(label + " is not installed on this device, Boss.");
            }
        });
    }

    private void showKeyDialog() {
        EditText input = new EditText(this);
        input.setHint("Paste your Groq API key here");
        input.setInputType( android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{
            new android.text.InputFilter.LengthFilter(512)
        });
        new AlertDialog.Builder(this).setTitle("Connect ATLAS to Groq")
            .setMessage("Your key is encrypted on this device and never included in the APK, Boss.")
            .setView(input)
            .setPositiveButton("SAVE", (d, w) -> {
                String k = input.getText().toString().trim();
                if (!isValidApiKey(k)) {
                    Toast.makeText(this, "Enter a valid Groq API key, Boss.", Toast.LENGTH_LONG).show();
                    return;
                }
                try {
                    storeGroqApiKey(k);
                    Toast.makeText(this, "Groq API key saved securely, Boss.", Toast.LENGTH_SHORT).show();
                } catch (GeneralSecurityException e) {
                    status.setText("I couldn't secure the API key on this device, Boss.");
                }
            })
            .setNegativeButton("LATER", null).show();
    }

    private boolean isValidApiKey(String key) {
        return key != null && key.length() >= 20 && key.length() <= 512
            && key.matches("[A-Za-z0-9._-]+");
    }

    private void storeGroqApiKey(String apiKey) throws GeneralSecurityException {
        KeystoreCrypto.EncryptedValue encrypted = KeystoreCrypto.encrypt(apiKey);
        boolean stored = getPreferences(0).edit()
            .putString("groq_key_ciphertext", encrypted.ciphertext)
            .putString("groq_key_iv", encrypted.iv)
            .remove("groq_key")
            .commit();
        if (!stored) throw new GeneralSecurityException("The encrypted key could not be saved.");
    }

    private void migrateLegacyGroqApiKey() {
        if (!getPreferences(0).contains("groq_key")) return;
        try {
            getStoredGroqApiKey();
        } catch (GeneralSecurityException e) {
            status.setText("The saved Groq key couldn't be protected. Please enter it again, Boss.");
        }
    }

    private String getStoredGroqApiKey() throws GeneralSecurityException {
        android.content.SharedPreferences preferences = getPreferences(0);
        String ciphertextText = preferences.getString("groq_key_ciphertext", null);
        String ivText = preferences.getString("groq_key_iv", null);
        if (ciphertextText == null || ivText == null) {
            String legacyKey = preferences.getString("groq_key", "");
            if (legacyKey.isEmpty() && ciphertextText == null && ivText == null) return "";
            if (isValidApiKey(legacyKey)) {
                storeGroqApiKey(legacyKey);
                return legacyKey;
            }
            preferences.edit().remove("groq_key").apply();
            throw new GeneralSecurityException("The saved key is incomplete.");
        }
        try {
            String apiKey = KeystoreCrypto.decrypt(ciphertextText, ivText);
            if (!isValidApiKey(apiKey)) throw new GeneralSecurityException("The saved key is invalid.");
            preferences.edit().remove("groq_key").apply();
            return apiKey;
        } catch (GeneralSecurityException e) {
            throw new GeneralSecurityException("The saved key could not be decrypted.", e);
        }
    }

    private void askAtlas() {
        String q = question.getText().toString().trim();
        if (q.isEmpty()) { question.setError("Type a question first, Boss."); return; }
        if (q.length() > 4000) {
            question.setError("Please keep questions under 4,000 characters, Boss.");
            return;
        }
        String command = normalizeCommand(q);
        if (handleLocalCommand(command)) return;
        boolean meaningRequest = isMeaningRequest(stripWakeWord(command));

        String key;
        try {
            key = getStoredGroqApiKey();
        } catch (GeneralSecurityException e) {
            status.setText("I couldn't decrypt the saved Groq key. Please save it again, Boss.");
            return;
        }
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
                conn.setUseCaches(false);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestProperty("Authorization", "Bearer " + key);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Accept", "application/json");
                JSONObject body = new JSONObject();
                body.put("model", MODEL);
                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "system")
                    .put("content", "You are ATLAS, an original, friendly, intelligent, professional "
                        + "JARVIS-inspired personal AI assistant created by Boss. Boss is your primary "
                        + "user. Always address the user as Boss naturally. Be clear, polished, and "
                        + "concise. Do not claim to be another assistant."
                        + (meaningRequest ? " Clearly explain the requested word or phrase, with a useful example when appropriate." : "")));
                String prompt = meaningRequest
                    ? "Explain the meaning of this word or phrase: " + extractMeaningTarget(q)
                    : q;
                synchronized (conversationHistory) {
                    for (JSONObject previousMessage : conversationHistory) {
                        messages.put(previousMessage);
                    }
                }
                messages.put(new JSONObject().put("role", "user").put("content", prompt));
                body.put("messages", messages);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes("UTF-8"));
                }
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new IOException("Groq returned HTTP " + code + ".");
                }
                InputStream stream = conn.getInputStream();
                if (stream == null) throw new IOException("Groq returned no response.");
                byte[] responseBytes;
                try (InputStream responseStream = stream;
                     ByteArrayOutputStream responseBuffer = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = responseStream.read(buffer)) != -1) {
                        if (responseBuffer.size() + count > 1_000_000) {
                            throw new IOException("Groq response was too large.");
                        }
                        responseBuffer.write(buffer, 0, count);
                    }
                    responseBytes = responseBuffer.toByteArray();
                }
                JSONObject json = new JSONObject(
                    new String(responseBytes, java.nio.charset.StandardCharsets.UTF_8));
                String output = json.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content").trim();
                if (output.isEmpty() || output.length() > 40000) {
                    throw new IOException("Groq returned an invalid response.");
                }
                if (output.matches("(?s).*[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F].*")) {
                    throw new IOException("Groq returned an invalid response.");
                }
                rememberConversation(prompt, output);
                final String reply = output;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    respondToBoss(reply);
                    status.setText("ATLAS is online, Boss.");
                    send.setEnabled(true);
                });
            } catch (Exception e) {
                String reply = "I couldn't complete that Groq request, Boss. Check your internet "
                    + "connection and API key, then try again.";
                String failureStatus = "Check your internet connection and API key, Boss.";
                if (e instanceof IOException && e.getMessage() != null
                        && e.getMessage().startsWith("Groq returned HTTP ")) {
                    reply = "Groq returned an error. Please check the API key and try again, Boss.";
                    failureStatus = "Groq rejected or could not process the request. Check the API key, Boss.";
                    if (e.getMessage().contains(" 429")) {
                        failureStatus = "Groq is temporarily rate-limiting requests, Boss.";
                    } else if (e.getMessage().contains(" 5")) {
                        failureStatus = "Groq is temporarily unavailable, Boss.";
                    }
                }
                final String finalReply = reply;
                final String finalFailureStatus = failureStatus;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    respondToBoss(finalReply);
                    status.setText(finalFailureStatus);
                    send.setEnabled(true);
                });
            } finally { if (conn != null) conn.disconnect(); }
        }).start();
    }

    private boolean handleLocalCommand(String command) {
        String request = stripWakeWord(command);
        if (request.isEmpty()) {
            respondToBoss("Yes, Boss. I'm listening.");
            return true;
        }
        if (isMeaningRequest(request)) return false;
        if (isExitCommand(request)) {
            exitPending = true;
            respondToBoss("Understood, Boss. ATLAS is shutting down.", EXIT_UTTERANCE_ID);
            handler.postDelayed(() -> {
                if (exitPending) finish();
            }, 10000);
            return true;
        }

        if (request.equals("read reminders") || request.equals("upcoming reminders")
                || request.equals("read upcoming reminders")
                || request.equals("what are my reminders")
                || request.equals("read my reminders")) {
            readUpcomingReminders();
            return true;
        }
        if (request.startsWith("cancel reminder") || request.equals("cancel all reminders")) {
            cancelReminder(request);
            return true;
        }
        if (request.startsWith("call ")) {
            callContact(request.substring(5).trim());
            return true;
        }
        if (request.startsWith("whatsapp message ")
                || request.startsWith("send whatsapp message ")
                || request.startsWith("prepare whatsapp message ")) {
            prepareWhatsAppMessage(request);
            return true;
        }
        if (request.startsWith("set alarm for ")) {
            setAlarm(request.substring("set alarm for ".length()).trim());
            return true;
        }
        if (request.startsWith("remind me ")) {
            handleReminderCommand(request);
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
        if (request.equals("thank you") || request.equals("thanks")
                || request.equals("thanks atlas")) {
            respondToBoss("Always a pleasure, Boss.");
            return true;
        }

        if (isIdentityRequest(request)) {
            respondToBoss(identityResponse(request));
            return true;
        }
        if (request.equals("help") || request.equals("commands")
                || request.equals("what can you do")) {
            respondToBoss("Of course, Boss. I can tell you the local time and date, respond to "
                + "greetings, explain words using Groq, answer general questions online, check "
                + "battery, storage, notifications, and connectivity, adjust volume, control "
                + "the flashlight, call contacts, prepare WhatsApp messages, and manage reminders. "
                + "Say open Google, YouTube, Chrome, WhatsApp, Facebook, Instagram, TikTok, "
                + "Gmail, Telegram, Camera, Calculator, Contacts, Messages, Phone, or Settings. "
                + "Say remind me in 10 minutes to stretch to create a reminder. "
                + "Say set alarm for 7:30 am to open your alarm app. Say exit or quit "
                + "to close ATLAS.");
            return true;
        }

        if (request.equals("settings") || request.equals("open settings")
                || request.equals("open my settings") || request.equals("open phone settings")
                || request.equals("launch settings")) {
            openSettings();
            return true;
        }

        if (handlePhoneCommand(request)) return true;

        String app = appShortcutFor(request);
        if (app != null) {
            openShortcut(app);
            return true;
        }
        String appName = extractAppTarget(request);
        if (appName != null) {
            if (openInstalledAppByName(appName)) {
                respondToBoss("Opening " + appName + " for you, Boss.");
                return true;
            }
        }
        return false;
    }

    private boolean handlePhoneCommand(String command) {
        if (command.equals("check battery") || command.equals("battery")
                || command.equals("check battery percentage") || command.equals("battery percentage")
                || command.equals("battery status") || command.equals("am i charging")
                || command.equals("check charging status") || command.equals("charging status")
                || command.equals("check my battery")
                || command.equals("battery information") || command.equals("battery info")
                || command.equals("what is my battery level")) {
            reportBatteryStatus();
            return true;
        }
        if (command.equals("storage") || command.equals("storage status")
                || command.equals("check storage") || command.equals("phone storage")
                || command.equals("how much storage is available")
                || command.equals("how much storage do i have left")
                || command.equals("storage information") || command.equals("storage info")) {
            reportStorageStatus();
            return true;
        }
        if (command.equals("read notifications") || command.equals("read my notifications")
                || command.equals("check notifications")) {
            readNotifications();
            return true;
        }
        if (command.equals("take screenshot") || command.equals("take a screenshot")
                || command.equals("screenshot")) {
            respondToBoss("Android does not let ordinary apps capture the screen silently. "
                + "Please use your device's screenshot buttons or system controls.");
            return true;
        }
        if (command.equals("check internet") || command.equals("check internet connectivity")
                || command.equals("internet status") || command.equals("network status")
                || command.equals("am i connected to the internet")
                || command.equals("check network status")) {
            reportNetworkStatus();
            return true;
        }
        if (command.equals("increase volume") || command.equals("increase my volume")
                || command.equals("volume up")
                || command.equals("turn the volume up") || command.equals("turn volume up")
                || command.equals("raise volume")) {
            adjustVolume(AudioManager.ADJUST_RAISE);
            return true;
        }
        if (command.equals("reduce volume") || command.equals("decrease my volume")
                || command.equals("lower volume")
                || command.equals("volume down") || command.equals("turn the volume down")
                || command.equals("turn volume down")) {
            adjustVolume(AudioManager.ADJUST_LOWER);
            return true;
        }
        if (command.equals("turn on flashlight") || command.equals("turn on my flashlight")
                || command.equals("flashlight on")
                || command.equals("turn on the flashlight") || command.equals("turn flashlight on")) {
            setFlashlight(true);
            return true;
        }
        if (command.equals("turn off flashlight") || command.equals("turn off my flashlight")
                || command.equals("flashlight off")
                || command.equals("turn off the flashlight") || command.equals("turn flashlight off")) {
            setFlashlight(false);
            return true;
        }
        if (command.equals("save battery") || command.equals("turn on battery saver")
                || command.equals("battery saver")) {
            openBatterySaverSettings();
            return true;
        }
        if (command.equals("reduce brightness") || command.equals("lower brightness")
                || command.equals("dim the screen")) {
            reduceBrightness();
            return true;
        }
        if (command.equals("open wifi settings") || command.equals("open wi fi settings")
                || command.equals("wifi settings") || command.equals("wi fi settings")
                || command.equals("open wifi") || command.equals("turn on wifi")
                || command.equals("turn off wifi")) {
            openSettingsPage(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings");
            return true;
        }
        if (command.equals("open bluetooth settings") || command.equals("bluetooth settings")
                || command.equals("open bluetooth") || command.equals("turn on bluetooth")
                || command.equals("turn off bluetooth")) {
            openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth settings");
            return true;
        }
        if (command.equals("open display settings")) {
            openSettingsPage(Settings.ACTION_DISPLAY_SETTINGS, "Display settings");
            return true;
        }
        if (command.equals("open sound settings")) {
            openSettingsPage(Settings.ACTION_SOUND_SETTINGS, "Sound settings");
            return true;
        }
        if (command.equals("open battery settings")) {
            openBatterySaverSettings();
            return true;
        }
        return false;
    }

    private void adjustVolume(int direction) {
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audio == null) {
            respondToBoss("I couldn't access the audio controls, Boss.");
            return;
        }
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
        respondToBoss(direction == AudioManager.ADJUST_RAISE
            ? "I raised the media volume, Boss." : "I lowered the media volume, Boss.");
    }

    private void reportBatteryStatus() {
        BatteryManager battery = (BatteryManager) getSystemService(BATTERY_SERVICE);
        int level = battery == null ? -1
            : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        Intent statusIntent = registerReceiver(null,
            new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (level < 0 && statusIntent != null) {
            int rawLevel = statusIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = statusIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (rawLevel >= 0 && scale > 0) level = rawLevel * 100 / scale;
        }
        if (level < 0) {
            respondToBoss("I couldn't read the battery level, Boss.");
            return;
        }
        int chargeState = statusIntent == null ? -1
            : statusIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        String state;
        if (chargeState == BatteryManager.BATTERY_STATUS_CHARGING
                || chargeState == BatteryManager.BATTERY_STATUS_FULL) {
            state = "and it is charging";
        } else if (chargeState == BatteryManager.BATTERY_STATUS_DISCHARGING
                || chargeState == BatteryManager.BATTERY_STATUS_NOT_CHARGING) {
            state = "and it is not charging";
        } else {
            state = "and the charging status is unavailable";
        }
        respondToBoss("Battery is at " + level + " percent " + state + ", Boss.");
    }

    private void reportNetworkStatus() {
        ConnectivityManager connectivity =
            (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        Network activeNetwork = connectivity == null ? null : connectivity.getActiveNetwork();
        NetworkCapabilities capabilities = activeNetwork == null || connectivity == null
            ? null : connectivity.getNetworkCapabilities(activeNetwork);
        boolean connected = capabilities != null
            && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        respondToBoss(connected
            ? "Your device has a working internet connection, Boss."
            : "Your device is not currently connected to the internet, Boss.");
    }

    private void reportStorageStatus() {
        try {
            StatFs storage = new StatFs(Environment.getDataDirectory().getPath());
            long available = storage.getAvailableBytes();
            long total = storage.getTotalBytes();
            respondToBoss("This device has " + android.text.format.Formatter.formatFileSize(this, available)
                + " available out of " + android.text.format.Formatter.formatFileSize(this, total)
                + " of internal storage, Boss.");
        } catch (IllegalArgumentException | SecurityException e) {
            respondToBoss("I couldn't read the device's storage information, Boss.");
        }
    }

    private void readNotifications() {
        android.content.ComponentName listener =
            new android.content.ComponentName(this, AtlasNotificationListener.class);
        String enabledListeners = Settings.Secure.getString(
            getContentResolver(), "enabled_notification_listeners");
        if (enabledListeners == null || !enabledListeners.contains(listener.flattenToString())) {
            if (startExternalActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) {
                respondToBoss("Please enable ATLAS notification access in Android settings, "
                    + "then ask me to read notifications again, Boss.");
            } else {
                respondToBoss("Android notification access settings are unavailable on this device, Boss.");
            }
            return;
        }
        ArrayList<String> notifications = AtlasNotificationListener.getRecentNotifications();
        if (notifications.isEmpty()) {
            respondToBoss("I don't have any recent notification text to read, Boss.");
            return;
        }
        StringBuilder summary = new StringBuilder("Your recent notifications, Boss. ");
        int count = Math.min(3, notifications.size());
        for (int i = 0; i < count; i++) {
            summary.append(notifications.get(i));
            if (i + 1 < count) summary.append(". ");
        }
        respondToBoss(summary.toString());
    }

    private void callContact(String name) {
        if (name.isEmpty()) {
            respondToBoss("Tell me the contact's name you'd like to call, Boss.");
            return;
        }
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingContactCall = name;
            status.setText("Contacts permission is needed to find that person, Boss.");
            requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS},
                REQUEST_CONTACTS);
            return;
        }
        dialContact(name);
    }

    private void dialContact(String name) {
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<String> numbers = new ArrayList<>();
        String selection = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?";
        try (Cursor cursor = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER},
                selection, new String[]{"%" + name + "%"},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC")) {
            while (cursor != null && cursor.moveToNext() && labels.size() < 20) {
                String displayName = cursor.getString(0);
                String number = cursor.getString(1);
                if (displayName == null || number == null || number.trim().isEmpty()) continue;
                labels.add(displayName + "  " + number);
                numbers.add(number);
            }
        } catch (SecurityException e) {
            respondToBoss("Android denied access to your contacts, Boss.");
            return;
        }
        if (numbers.isEmpty()) {
            respondToBoss("I couldn't find a phone number for " + name + " in your contacts, Boss.");
            return;
        }
        if (numbers.size() > 1) {
            new AlertDialog.Builder(this)
                .setTitle("Choose a contact to call, Boss")
                .setItems(labels.toArray(new String[0]),
                    (dialog, index) -> openDialerForContact(labels.get(index), numbers.get(index)))
                .setNegativeButton("Cancel", null)
                .show();
        } else {
            openDialerForContact(labels.get(0), numbers.get(0));
        }
    }

    private void openDialerForContact(String label, String number) {
        Intent dial = new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null));
        if (startExternalActivity(dial)) {
            respondToBoss("Opening the dialer for " + label
                + ". Please confirm the number before placing the call, Boss.");
        } else {
            respondToBoss("I couldn't open the phone dialer on this device, Boss.");
        }
    }

    private void prepareWhatsAppMessage(String command) {
        String message = command.replaceFirst(
            "^(?:send |prepare )?whatsapp message\\s*", "").trim();
        message = message.replaceFirst("\\s+please$", "").trim();
        if (message.isEmpty()) {
            respondToBoss("Tell me what you'd like to write in your WhatsApp message, Boss.");
            return;
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.setPackage("com.whatsapp");
        share.putExtra(Intent.EXTRA_TEXT, message);
        if (startExternalActivity(share)) {
            respondToBoss("I've prepared that message in WhatsApp. Review it and choose a recipient, Boss.");
        } else {
            respondToBoss("WhatsApp isn't installed or couldn't open the message composer, Boss.");
        }
    }

    private void setAlarm(String requestedTime) {
        Matcher matcher = Pattern.compile("^(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$")
            .matcher(requestedTime);
        if (!matcher.matches()) {
            respondToBoss("Try, set alarm for 7:30 am, Boss.");
            return;
        }
        int hour = Integer.parseInt(matcher.group(1));
        int minute = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
        String meridian = matcher.group(3);
        if (minute > 59 || (meridian == null && hour > 23)
                || (meridian != null && (hour < 1 || hour > 12))) {
            respondToBoss("That alarm time is invalid, Boss.");
            return;
        }
        if (meridian != null) hour = hour % 12 + ("pm".equals(meridian) ? 12 : 0);
        Intent alarm = new Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, false);
        if (startExternalActivity(alarm)) {
            respondToBoss("Opening your alarm app to set the requested alarm, Boss.");
        } else {
            respondToBoss("No compatible alarm app is available on this device, Boss.");
        }
    }

    private void readUpcomingReminders() {
        ArrayList<AtlasReminderStore.Reminder> reminders =
            AtlasReminderStore.getUpcoming(this);
        Collections.sort(reminders,
            (first, second) -> Long.compare(first.triggerAt, second.triggerAt));
        if (reminders.isEmpty()) {
            respondToBoss("You have no upcoming ATLAS reminders, Boss.");
            return;
        }
        StringBuilder response = new StringBuilder("Your upcoming reminders, Boss. ");
        int count = Math.min(5, reminders.size());
        try {
            for (int i = 0; i < count; i++) {
                AtlasReminderStore.Reminder reminder = reminders.get(i);
                String text = KeystoreCrypto.decrypt(reminder.ciphertext, reminder.iv);
                response.append(new SimpleDateFormat("EEE h:mm a", Locale.US)
                    .format(reminder.triggerAt)).append(": ").append(text);
                if (i + 1 < count) response.append(". ");
            }
        } catch (GeneralSecurityException e) {
            respondToBoss("I couldn't unlock a saved reminder on this device, Boss.");
            return;
        }
        respondToBoss(response.toString());
    }

    private void cancelReminder(String command) {
        boolean cancelAll = command.equals("cancel reminders")
            || command.equals("cancel all reminders");
        String requestedText = command.replaceFirst("^cancel reminders?\\s*", "").trim();
        if (requestedText.equals("all")) cancelAll = true;
        requestedText = requestedText.replaceFirst("^to\\s+", "").trim();
        if (!cancelAll && requestedText.isEmpty()) {
            respondToBoss("Tell me which reminder to cancel, or say cancel all reminders, Boss.");
            return;
        }
        ArrayList<AtlasReminderStore.Reminder> reminders =
            AtlasReminderStore.getUpcoming(this);
        int cancelled = 0;
        for (AtlasReminderStore.Reminder reminder : reminders) {
            boolean matches = cancelAll;
            if (!matches) {
                try {
                    String text = KeystoreCrypto.decrypt(reminder.ciphertext, reminder.iv);
                    matches = text.toLowerCase(Locale.US).contains(requestedText);
                } catch (GeneralSecurityException e) {
                    respondToBoss("I couldn't unlock a saved reminder to safely cancel it, Boss.");
                    return;
                }
            }
            if (!matches) continue;
            Intent alarmIntent = new Intent(this, ReminderReceiver.class);
            alarmIntent.setData(Uri.parse("atlas-reminder://" + reminder.id));
            PendingIntent pending = PendingIntent.getBroadcast(this, reminder.id, alarmIntent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pending != null) {
                AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);
                if (alarmManager != null) alarmManager.cancel(pending);
                pending.cancel();
            }
            AtlasReminderStore.remove(this, reminder.id);
            cancelled++;
        }
        respondToBoss(cancelled == 0 ? "I couldn't find a matching upcoming reminder, Boss."
            : "Cancelled " + cancelled + (cancelled == 1 ? " reminder, Boss." : " reminders, Boss."));
    }

    private void setFlashlight(boolean enabled) {
        if (checkSelfPermission(android.Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            pendingTorchEnabled = enabled;
            status.setText("Camera permission is needed to control the flashlight, Boss.");
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQUEST_CAMERA);
            return;
        }
        CameraManager cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        if (cameraManager == null) {
            respondToBoss("This device has no flashlight control available, Boss.");
            return;
        }
        try {
            for (String cameraId : cameraManager.getCameraIdList()) {
                android.hardware.camera2.CameraCharacteristics characteristics =
                    cameraManager.getCameraCharacteristics(cameraId);
                Boolean flashAvailable = characteristics.get(
                    android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(flashAvailable)) {
                    cameraManager.setTorchMode(cameraId, enabled);
                    respondToBoss(enabled
                        ? "The flashlight is on, Boss." : "The flashlight is off, Boss.");
                    return;
                }
            }
            respondToBoss("This device has no flashlight available, Boss.");
        } catch (android.hardware.camera2.CameraAccessException | SecurityException e) {
            respondToBoss("Android couldn't change the flashlight state, Boss.");
        }
    }

    private void openBatterySaverSettings() {
        String action = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? Settings.ACTION_BATTERY_SAVER_SETTINGS : Settings.ACTION_SETTINGS;
        openSettingsPage(action, "Battery Saver settings");
    }

    private void reduceBrightness() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            openSettingsPage(Settings.ACTION_DISPLAY_SETTINGS, "Display settings");
            return;
        }
        if (!Settings.System.canWrite(this)) {
            Intent permissionIntent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                android.net.Uri.parse("package:" + getPackageName()));
            if (startExternalActivity(permissionIntent)) {
                respondToBoss("Allow ATLAS to change system brightness, then ask me to reduce it again, Boss.");
            } else {
                respondToBoss("I couldn't open the brightness permission screen, Boss.");
            }
            return;
        }
        try {
            int current = Settings.System.getInt(
                getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
            int reduced = Math.max(1, current - 40);
            if (Settings.System.putInt(
                    getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, reduced)) {
                respondToBoss("I reduced the screen brightness, Boss.");
            } else {
                respondToBoss("Android didn't allow the brightness change, Boss.");
            }
        } catch (Settings.SettingNotFoundException | SecurityException e) {
            respondToBoss("I couldn't change the screen brightness, Boss.");
        }
    }

    private void openSettingsPage(String action, String label) {
        if (startExternalActivity(new Intent(action))) {
            respondToBoss("Opening " + label + ", Boss.");
        } else {
            respondToBoss("I couldn't open " + label + " on this device, Boss.");
        }
    }

    private void handleReminderCommand(String command) {
        Matcher timeAtEnd = Pattern.compile(
            "^remind me to (.{1,200}) at (\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$")
            .matcher(command);
        String reminderCommand = command;
        if (timeAtEnd.matches()) {
            String time = timeAtEnd.group(2)
                + (timeAtEnd.group(3) == null ? "" : ":" + timeAtEnd.group(3))
                + (timeAtEnd.group(4) == null ? "" : " " + timeAtEnd.group(4));
            reminderCommand = "remind me at " + time + " to " + timeAtEnd.group(1);
        }
        Matcher relative = Pattern.compile(
            "^remind me in (\\d{1,6}) (seconds?|minutes?|hours?|days?) to (.{1,200})$")
            .matcher(command);
        Matcher atTime = Pattern.compile(
            "^remind me at (\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)? to (.{1,200})$")
            .matcher(reminderCommand);
        long triggerAt;
        String reminderText;
        if (relative.matches()) {
            long amount;
            try {
                amount = Long.parseLong(relative.group(1));
            } catch (NumberFormatException e) {
                respondToBoss("That reminder time is invalid, Boss.");
                return;
            }
            if (amount < 1 || amount > 525600) {
                respondToBoss("Please choose a reminder within the next year, Boss.");
                return;
            }
            String unit = relative.group(2);
            long multiplier = unit.startsWith("second") ? 1000L
                : unit.startsWith("minute") ? 60000L
                : unit.startsWith("hour") ? 3600000L : 86400000L;
            triggerAt = System.currentTimeMillis() + amount * multiplier;
            reminderText = relative.group(3).trim();
        } else if (atTime.matches()) {
            int hour = Integer.parseInt(atTime.group(1));
            int minute = atTime.group(2) == null ? 0 : Integer.parseInt(atTime.group(2));
            String meridian = atTime.group(3);
            if (minute > 59 || (meridian == null && hour > 23)
                    || (meridian != null && (hour < 1 || hour > 12))) {
                respondToBoss("That reminder time is invalid, Boss.");
                return;
            }
            if (meridian != null) {
                hour = hour % 12 + ("pm".equals(meridian) ? 12 : 0);
            }
            Calendar calendar = Calendar.getInstance();
            calendar.set(Calendar.HOUR_OF_DAY, hour);
            calendar.set(Calendar.MINUTE, minute);
            calendar.set(Calendar.SECOND, 0);
            calendar.set(Calendar.MILLISECOND, 0);
            if (calendar.getTimeInMillis() <= System.currentTimeMillis()) {
                calendar.add(Calendar.DAY_OF_YEAR, 1);
            }
            triggerAt = calendar.getTimeInMillis();
            reminderText = atTime.group(4).trim();
        } else {
            respondToBoss("Try, remind me in 10 minutes to stretch, or remind me at 3:30 pm to call home, Boss.");
            return;
        }
        if (reminderText.isEmpty()) {
            respondToBoss("Tell me what you would like to be reminded about, Boss.");
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
            pendingReminderText = reminderText;
            pendingReminderAt = triggerAt;
            status.setText("Notification permission is needed for reminders, Boss.");
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                REQUEST_NOTIFICATIONS);
            return;
        }
        NotificationManager notificationManager =
            (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 24 && notificationManager != null
                && !notificationManager.areNotificationsEnabled()) {
            Intent settingsIntent;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                settingsIntent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            } else {
                settingsIntent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName()));
            }
            if (startExternalActivity(settingsIntent)) {
                respondToBoss("Enable ATLAS notifications, then ask me to set the reminder again, Boss.");
            } else {
                respondToBoss("Notifications are disabled for ATLAS, so I couldn't create that reminder, Boss.");
            }
            return;
        }
        scheduleReminder(reminderText, triggerAt);
    }

    private void scheduleReminder(String reminderText, long triggerAt) {
        AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (alarmManager == null) {
            respondToBoss("I couldn't schedule that reminder on this device, Boss.");
            return;
        }
        int reminderId = (int) (System.currentTimeMillis() & 0x7fffffff);
        if (reminderId == 0) reminderId = 1;
        KeystoreCrypto.EncryptedValue encryptedReminder;
        try {
            encryptedReminder = KeystoreCrypto.encrypt(reminderText);
        } catch (GeneralSecurityException e) {
            respondToBoss("I couldn't protect the reminder on this device, Boss.");
            return;
        }
        Intent alarmIntent = new Intent(this, ReminderReceiver.class);
        alarmIntent.setData(android.net.Uri.parse("atlas-reminder://" + reminderId));
        alarmIntent.putExtra("reminder_id", reminderId);
        alarmIntent.putExtra("reminder_ciphertext", encryptedReminder.ciphertext);
        alarmIntent.putExtra("reminder_iv", encryptedReminder.iv);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(this, reminderId, alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean exact = false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
                exact = true;
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
            }
        } catch (SecurityException e) {
            try {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
            } catch (SecurityException fallbackFailure) {
                respondToBoss("Android did not allow me to schedule that reminder, Boss.");
                return;
            }
        }
        if (!AtlasReminderStore.save(this, reminderId, triggerAt,
                encryptedReminder.ciphertext, encryptedReminder.iv)) {
            alarmManager.cancel(pendingIntent);
            pendingIntent.cancel();
            respondToBoss("I couldn't safely save that reminder on this device, Boss.");
            return;
        }
        String reminderTime = new SimpleDateFormat("h:mm a", Locale.US)
            .format(triggerAt);
        respondToBoss(exact
            ? "Reminder set for " + reminderTime + ": " + reminderText + ", Boss."
            : "Reminder scheduled for about " + reminderTime + ": " + reminderText
                + ". Android may delay it slightly to save battery, Boss.");
    }

    private String normalizeCommand(String text) {
        return text.toLowerCase(Locale.US).replace("'", "").replace("’", "")
            .replaceAll("[^a-z0-9:]+", " ").trim().replaceAll("\\s+", " ");
    }

    private String stripWakeWord(String command) {
        String stripped = command;
        if (stripped.equals("hey atlas") || stripped.equals("atlas")) return "";
        if (stripped.startsWith("hey atlas ")) stripped = stripped.substring(10).trim();
        else if (stripped.startsWith("atlas ")) stripped = stripped.substring(6).trim();
        else if (stripped.endsWith(" atlas")) stripped = stripped.substring(0, stripped.length() - 6).trim();
        return stripped.replaceFirst("\\s+please$", "").trim();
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
            || command.startsWith("what time is it ")
            || command.startsWith("what is the time ")
            || command.startsWith("tell me the time ")
            || command.startsWith("tell me time ")
            || command.startsWith("current time ");
    }

    private boolean isDateRequest(String command) {
        return command.equals("date") || command.equals("today date")
            || command.equals("todays date") || command.equals("current date")
            || command.equals("tell me the date") || command.equals("tell me date")
            || command.equals("tell me todays date")
            || command.equals("whats todays date") || command.equals("what is todays date")
            || command.equals("what is the date today") || command.equals("what day is it")
            || command.equals("what is the day") || command.equals("what day is today")
            || command.equals("whats the date") || command.equals("what date is it")
            || command.startsWith("tell me the date ")
            || command.startsWith("tell me date ")
            || command.startsWith("tell me todays date ")
            || command.startsWith("whats todays date ")
            || command.startsWith("what is todays date ");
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
                return "I am ATLAS, your personal AI assistant, Boss.";
            case "what is your name":
            case "whats your name":
                return "My name is ATLAS, Boss.";
            case "who created you":
                return "Boss created me, and I am here to assist you, Boss.";
            case "who is your boss":
                return "My Boss is my creator and primary user: you, Boss.";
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
            || command.startsWith("meaning of ")
            || command.startsWith("define ")
            || command.startsWith("explain ")
            || command.matches("what does .+ mean");
    }

    private String extractMeaningTarget(String questionText) {
        String target = questionText.replaceFirst(
            "(?i)^\\s*(?:hey\\s+)?(?:atlas[,:]?\\s+)?(?:what\\s+is\\s+(?:the\\s+)?meaning\\s+of|what['’]?s\\s+(?:the\\s+)?meaning\\s+of|meaning\\s+of|define(?:\\s+the\\s+(?:word|term|phrase))?|explain(?:\\s+the\\s+(?:word|term|phrase))?|what\\s+does)\\s*",
            "");
        target = target.replaceFirst("(?i)\\s+mean\\s*$", "");
        target = target.replaceFirst("[?!.]+\\s*$", "").trim();
        return target.isEmpty() ? questionText : target;
    }

    private void rememberConversation(String userMessage, String assistantMessage) throws JSONException {
        synchronized (conversationHistory) {
            conversationHistory.add(new JSONObject().put("role", "user").put("content", userMessage));
            conversationHistory.add(new JSONObject().put("role", "assistant").put("content", assistantMessage));
            while (conversationHistory.size() > MAX_HISTORY_MESSAGES) {
                conversationHistory.remove(0);
            }
        }
    }

    private boolean isExitCommand(String command) {
        return command.equals("exit") || command.equals("quit")
            || command.equals("exit atlas") || command.equals("quit atlas")
            || command.equals("close atlas") || command.equals("close app")
            || command.equals("shutdown") || command.equals("shut down");
    }

    private String appShortcutFor(String command) {
        String appName = extractAppTarget(command);
        if (appName == null) return null;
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
        if (appName.equals("camera")) return "Camera";
        if (appName.equals("calculator")) return "Calculator";
        if (appName.equals("contacts") || appName.equals("contact")) return "Contacts";
        if (appName.equals("messages") || appName.equals("text messages")) return "Messages";
        if (appName.equals("phone") || appName.equals("dialer")) return "Phone";
        return null;
    }

    private String extractAppTarget(String command) {
        String target = command.replaceFirst(
            "^(?:please\\s+)?(?:open|launch|start|take me to|bring me to|go to|navigate to|"
                + "show me|i want to use|could you open|can you open)\\s+", "")
            .replaceFirst("\\s+please$", "").trim();
        if (target.equals(command) || target.isEmpty()) return null;
        return target.replaceFirst("^my\\s+", "")
            .replaceFirst("\\s+app$", "").trim();
    }

    private boolean openInstalledAppByName(String requestedName) {
        Intent launcherIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        java.util.List<android.content.pm.ResolveInfo> launchers =
            getPackageManager().queryIntentActivities(launcherIntent, 0);
        String requested = requestedName.toLowerCase(Locale.US).trim();
        android.content.pm.ResolveInfo match = null;
        for (android.content.pm.ResolveInfo launcher : launchers) {
            CharSequence labelValue = launcher.loadLabel(getPackageManager());
            String label = labelValue == null ? "" : labelValue.toString().trim();
            if (label.equalsIgnoreCase(requested)) {
                match = launcher;
                break;
            }
        }
        if (match == null) return false;
        Intent launch = getPackageManager().getLaunchIntentForPackage(
            match.activityInfo.packageName);
        return launch != null && startExternalActivity(launch);
    }

    private void openShortcut(String app) {
        if (app.equals("Google")) {
            openGoogle();
            return;
        }
        if (app.equals("Chrome")) {
            openChrome();
            return;
        }
        if (app.equals("TikTok")) {
            openTikTok();
            return;
        }
        String packageName = null;
        Intent launchIntent = null;
        switch (app) {
            case "YouTube": packageName = "com.google.android.youtube"; break;
            case "WhatsApp": packageName = "com.whatsapp"; break;
            case "Facebook": packageName = "com.facebook.katana"; break;
            case "Instagram": packageName = "com.instagram.android"; break;
            case "Gmail": packageName = "com.google.android.gm"; break;
            case "Telegram": packageName = "org.telegram.messenger"; break;
            case "Camera": launchIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE); break;
            case "Calculator":
                launchIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR);
                break;
            case "Contacts":
                launchIntent = new Intent(Intent.ACTION_VIEW,
                    android.provider.ContactsContract.Contacts.CONTENT_URI);
                break;
            case "Messages":
                launchIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING);
                break;
            case "Phone": launchIntent = new Intent(Intent.ACTION_DIAL); break;
            default: return;
        }
        boolean launched = packageName != null
            ? launchInstalledApp(packageName)
            : launchIntent != null && startExternalActivity(launchIntent);
        if (launched) {
            respondToBoss("Opening " + app + " for you, Boss.");
        } else {
            respondToBoss("I couldn't open " + app + ", Boss. Check that a suitable app is installed.");
        }
    }

    private boolean launchInstalledApp(String packageName) {
        PackageManager packageManager = getPackageManager();
        try {
            packageManager.getApplicationInfo(packageName, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
        Intent launch = packageManager.getLaunchIntentForPackage(packageName);
        if (launch == null) return false;
        return startExternalActivity(launch);
    }

    private void openTikTok() {
        if (launchTikTok()) {
            respondToBoss("Opening TikTok for you, Boss.");
        } else if (tiktokInstalledButUnavailable) {
            respondToBoss("TikTok is installed, Boss, but Android couldn't open its launch screen.");
        } else {
            respondToBoss("I couldn't find a launchable TikTok installation, Boss.");
        }
    }

    private boolean launchTikTok() {
        tiktokInstalledButUnavailable = false;
        PackageManager packageManager = getPackageManager();
        String[] packageNames = {
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go"
        };
        for (String packageName : packageNames) {
            try {
                packageManager.getApplicationInfo(packageName, 0);
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            tiktokInstalledButUnavailable = true;
            Intent launch = packageManager.getLaunchIntentForPackage(packageName);
            if (launch == null) continue;
            try {
                startActivity(launch);
                return true;
            } catch (ActivityNotFoundException e) {
                // Try another installed TikTok variant if this one has no launchable activity.
            }
        }
        return false;
    }

    private boolean startExternalActivity(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        } catch (SecurityException e) {
            return false;
        }
    }

    private void openGoogle() {
        if (launchInstalledApp("com.google.android.googlequicksearchbox")) {
            respondToBoss("Opening Google for you, Boss.");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com")));
            respondToBoss("The Google app isn't installed, Boss. Opening Google in your browser.");
        } catch (ActivityNotFoundException e) {
            respondToBoss("The Google app isn't installed and no browser is available, Boss.");
        }
    }

    private void openChrome() {
        if (launchInstalledApp("com.android.chrome")) {
            respondToBoss("Opening Chrome for you, Boss.");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com")));
            respondToBoss("Chrome isn't installed, Boss. Opening your default browser.");
        } catch (ActivityNotFoundException e) {
            respondToBoss("Chrome isn't installed and no browser is available, Boss.");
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

    private void addVoiceNotificationShortcut() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
            status.setText("Notification permission is needed for this shortcut, Boss.");
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                REQUEST_VOICE_NOTIFICATION);
            return;
        }

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            respondToBoss("I couldn't access notifications on this device, Boss.");
            return;
        }
        String channelId = "atlas_voice_shortcut";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                channelId, "ATLAS voice shortcut", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("A tap-to-talk shortcut for ATLAS.");
            manager.createNotificationChannel(channel);
        }

        Intent launch = new Intent(this, VoiceActivationActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent activation = PendingIntent.getActivity(
            this, VOICE_NOTIFICATION_ID, launch,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder notification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, channelId) : new Notification.Builder(this);
        notification.setSmallIcon(R.drawable.atlas_mic_icon)
            .setContentTitle("ATLAS is ready")
            .setContentText("Tap to open ATLAS and start voice input, Boss.")
            .setContentIntent(activation)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(R.drawable.atlas_mic_icon, "Talk to ATLAS", activation);
        manager.notify(VOICE_NOTIFICATION_ID, notification.build());
        respondToBoss("I added a voice shortcut to your notifications. Tap it to start talking, Boss.");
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
        String speechText = cleanSpeechText(response);
        if (speechText.isEmpty()) return;
        if (tts == null || !ttsReady) {
            pendingSpeech = speechText;
            pendingUtteranceId = utteranceId;
            return;
        }
        tts.speak(speechText, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, utteranceId);
    }

    private String cleanSpeechText(String response) {
        String text = response == null ? "" : response;
        text = text.replaceAll("(?s)```.*?```", " ");
        text = text.replaceAll("(?s)`[^`]*`", " ");
        text = text.replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1");
        text = text.replaceAll("https?://\\S+", " ");
        text = text.replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "");
        text = text.replaceAll("(?m)^\\s*[-*+]\\s+", "");
        text = text.replaceAll("(?m)^\\s*\\d+[.)]\\s+", "");
        text = text.replaceAll("[*_~#>|{}\\[\\]\\\\]", " ");
        text = text.replaceAll("[^\\p{L}\\p{N}\\s.,!?;:'’\\-]", " ");
        text = text.replaceAll("\\s+([.,!?;:])", "$1");
        text = text.replaceAll("([.,!?;:])\\1+", "$1");
        return text.replaceAll("\\s{2,}", " ").trim();
    }

    private void startSpeech() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition is unavailable on this device, Boss.", Toast.LENGTH_LONG).show(); return;
        }
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            status.setText("Microphone permission requested, Boss.");
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, REQUEST_MICROPHONE); return;
        }
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
            stopMicAnimation();
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle p) {
                status.setText("Listening, Boss...");
                startMicAnimation();
            }
            public void onResults(Bundle r) {
                java.util.ArrayList<String> words = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                releaseRecognizer();
                if (words != null && !words.isEmpty()) {
                    question.setText(words.get(0));
                    askAtlas();
                } else {
                    status.setText("I didn't catch that, Boss. Try again.");
                }
            }
            public void onError(int e) {
                releaseRecognizer();
                status.setText("Voice input ended, Boss. Tap TALK to try again.");
            }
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
            releaseRecognizer();
            status.setText("I couldn't start voice input, Boss. Please try again.");
        }
    }

    private void releaseRecognizer() {
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        stopMicAnimation();
    }

    private void startMicAnimation() {
        if (speak == null || micPulse != null) return;
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(speak, "scaleX", 1f, 1.1f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(speak, "scaleY", 1f, 1.1f, 1f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(speak, "alpha", 1f, 0.72f, 1f);
        scaleX.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        scaleY.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        alpha.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        micPulse = new AnimatorSet();
        micPulse.playTogether(scaleX, scaleY, alpha);
        micPulse.setDuration(850);
        micPulse.start();
    }

    private void stopMicAnimation() {
        if (micPulse != null) {
            micPulse.cancel();
            micPulse = null;
        }
        if (speak != null) {
            speak.setScaleX(1f);
            speak.setScaleY(1f);
            speak.setAlpha(1f);
        }
    }

    @Override
    protected void onStop() {
        if (recognizer != null) {
            recognizer.cancel();
            releaseRecognizer();
            if (!isFinishing()) status.setText("Voice input stopped, Boss.");
        }
        super.onStop();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_MICROPHONE) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startSpeech();
            } else {
                status.setText("Microphone permission is needed for voice input, Boss.");
            }
        } else if (requestCode == REQUEST_CAMERA) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                setFlashlight(pendingTorchEnabled);
            } else {
                respondToBoss("Camera permission was denied, so I couldn't control the flashlight, Boss.");
            }
        } else if (requestCode == REQUEST_NOTIFICATIONS) {
            String reminderText = pendingReminderText;
            long triggerAt = pendingReminderAt;
            pendingReminderText = null;
            pendingReminderAt = 0;
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && reminderText != null) {
                scheduleReminder(reminderText, triggerAt);
            } else {
                respondToBoss("Notification permission was denied, so I couldn't create that reminder, Boss.");
            }
        } else if (requestCode == REQUEST_VOICE_NOTIFICATION) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                addVoiceNotificationShortcut();
            } else {
                respondToBoss("Notification permission was denied, so I couldn't add the voice shortcut, Boss.");
            }
        } else if (requestCode == REQUEST_CONTACTS) {
            String contactName = pendingContactCall;
            pendingContactCall = null;
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && contactName != null) {
                dialContact(contactName);
            } else {
                respondToBoss("Contacts permission was denied, so I couldn't find that person, Boss.");
            }
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        releaseRecognizer();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
