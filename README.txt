ATLAS Android app

WHAT IT INCLUDES
- Original ATLAS navy/cyan dashboard with emblem, live local clock, and date
- Custom electric-cyan ATLAS launcher icon, including adaptive icons on Android 8.0+
- Colorful two-column shortcuts for Google, YouTube, Chrome, WhatsApp, Facebook,
  Instagram, TikTok, Gmail, Telegram, and Android Settings
- Groq online chat using openai/gpt-oss-120b
- Voice input using Android speech recognition
- Spoken replies using Android TextToSpeech
- Groq API key encrypted with AES-GCM using an Android Keystore key
- Offline voice and text commands for local time/date, greetings, identity, status, help, app
  shortcuts, phone settings, battery/connectivity status, volume, flashlight, reminders, and
  exiting ATLAS
- Meaning/define/explain requests and ordinary questions use Groq with recent conversation
  context
- Home-screen ATLAS microphone widget; tapping it opens the app and starts user-initiated
  voice recognition. Add it by long-pressing the home screen and choosing Widgets > ATLAS.
- Quick Settings tile for user-initiated voice activation
- Android VoiceInteractionService integration so ATLAS can be selected as the default
  digital assistant; use the dashboard's "Set as default assistant" button
- Optional notification shortcut; tapping it opens ATLAS and then requests speech input
- Reminders delivered through Android notifications; reminder text is encrypted until delivery

BUILD
Push to main/master or run the "Build ATLAS APK" workflow from the Actions tab. Download the
ATLAS-debug-APK artifact from the completed workflow run. The APK is at:
app/build/outputs/apk/debug/app-debug.apk

The project uses Android Gradle Plugin 8.13.2, Gradle 8.13, Java 17, and Android SDK 36. It has
no third-party runtime dependencies. Groq keys are encrypted locally with Android Keystore and
sent only to the fixed HTTPS Groq endpoint; a key used by any client app can still be extracted
from a compromised or instrumented device, so a secure backend is preferable for public
distribution. Voice input is started after a user taps TALK, the widget, or the Quick Settings
tile or explicitly added notification shortcut, or when Android invokes ATLAS as the selected
assistant; it requires microphone permission plus an available speech-recognition service. The
notification shortcut asks for notification permission when enabled and only starts speech after
the user taps it. Android and device manufacturers control whether an always-on wake word is
available for third-party assistants and which phrase activates it; ATLAS does not run a
background microphone listener. Long-press either volume button while the ATLAS screen is open
to start voice input. Android does not allow an ordinary app to capture volume keys globally
while it is in the background.
Reminders request notification permission only when one is created. Some settings actions open
Android settings because the OS does not allow apps to silently change those protected controls.
Time/date commands use the device's local clock and work offline. The assistant addresses its
primary user as Boss. App shortcuts only open apps installed on the device.

SIGNING
When configured, debug and release APKs use one permanent signing certificate. GitHub Actions
uses the permanent key when both of these repository Actions secrets are configured; otherwise
it still builds and verifies a debug APK with Android's automatically generated debug key:
- ATLAS_DEBUG_KEYSTORE_BASE64: the Base64 text of the private atlas-debug.keystore file
- ATLAS_DEBUG_KEYSTORE_PASSWORD: the password for that keystore

Add them in the repository at Settings > Secrets and variables > Actions > New repository secret.
Keep the keystore and password files separate and private. Never commit or share either value in
source code, issues, or workflow logs. Changing the signing certificate prevents in-place updates:
uninstall an older build signed with a different certificate once; all builds signed with this
permanent certificate can update each other while retaining application ID com.atlas.assistant.
The workflow verifies APK integrity, package name, min/target SDK, and (when configured)
certificate fingerprint before publishing the ATLAS-debug-APK artifact.

The supplied background image was not present in the repository or uploaded project files.
The home screen therefore uses original vector artwork and layered navy/blue gradients instead.
