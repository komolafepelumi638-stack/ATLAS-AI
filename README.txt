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
- Optional notification shortcut; tapping it opens ATLAS and then requests speech input
- Reminders delivered through Android notifications; reminder text is encrypted until delivery

BUILD
Push to main/master or run the "Build ATLAS APK" workflow from the Actions tab. Download the
ATLAS-debug-APK artifact from the completed workflow run. The APK is at:
app/build/outputs/apk/debug/app-debug.apk

The project uses Android Gradle Plugin 8.6.1, Gradle 8.7, Java 17, and Android SDK 35. It has
no third-party runtime dependencies. Groq keys are encrypted locally with Android Keystore and
sent only to the fixed HTTPS Groq endpoint; a key used by any client app can still be extracted
from a compromised or instrumented device, so a secure backend is preferable for public
distribution. Voice input is started only after a user taps TALK, the widget, or the Quick
Settings tile or explicitly added notification shortcut, and requires microphone permission plus
an available speech-recognition service. The notification shortcut asks for notification
permission when enabled and only starts speech after the user taps it.
Reminders request notification permission only when one is created. Some settings actions open
Android settings because the OS does not allow apps to silently change those protected controls.
Time/date commands use the device's local clock and work offline. The assistant addresses its
primary user as Boss. App shortcuts only open apps installed on the device.

SIGNING
Debug and release APKs use one permanent signing certificate. GitHub Actions requires these
repository Actions secrets; it stops rather than falling back to Android's temporary debug key
if either is missing:
- ATLAS_DEBUG_KEYSTORE_BASE64: the Base64 text of the private atlas-debug.keystore file
- ATLAS_DEBUG_KEYSTORE_PASSWORD: the password for that keystore

Add them in the repository at Settings > Secrets and variables > Actions > New repository secret.
Keep the keystore and password files separate and private. Never commit or share either value in
source code, issues, or workflow logs. Changing the signing certificate prevents in-place updates:
uninstall an older build signed with a different certificate once; all builds signed with this
permanent certificate can update each other while retaining application ID com.atlas.assistant.
The workflow verifies APK integrity, package name, min/target SDK, and certificate fingerprint
before publishing the ATLAS-debug-APK artifact.

The supplied background image was not present in the repository or uploaded project files.
The home screen therefore uses original vector artwork and layered navy/blue gradients instead.
