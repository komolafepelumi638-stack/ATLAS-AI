ATLAS Android app

WHAT IT INCLUDES
- Original ATLAS navy/cyan dashboard with emblem, live local clock, and date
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
- Home-screen widget and Quick Settings tile for user-initiated voice activation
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
Settings tile, and requires microphone permission plus an available speech-recognition service.
Reminders request notification permission only when one is created. Some settings actions open
Android settings because the OS does not allow apps to silently change those protected controls.
Time/date commands use the device's local clock and work offline. The assistant addresses its
primary user as Boss. App shortcuts only open apps installed on the device.

SIGNING
The Actions workflow requires repository secrets named ATLAS_DEBUG_KEYSTORE_BASE64 and
ATLAS_DEBUG_KEYSTORE_PASSWORD. They must contain the Base64-encoded PKCS12 signing keystore and
its password. The keystore must use the alias "atlas-debug". Keep the same keystore for all future
builds; replacing it prevents Android from applying an update over an install signed by the old
key. Local builds without these environment variables continue to use Android's default debug
signing key.

The supplied background image was not present in the repository or uploaded project files.
The home screen therefore uses original vector artwork and layered navy/blue gradients instead.
