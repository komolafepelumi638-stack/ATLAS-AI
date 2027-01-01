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
  shortcuts, phone settings, battery/storage/connectivity status, volume, flashlight, reminders,
  alarms, contact dialing, WhatsApp message preparation, and exiting ATLAS
- More flexible app-launch phrasing, including "take me to" and "I want to use", with installed
  launcher apps matched by their visible app name
- Optional notification reading after the user enables Android notification access; recent
  notification text is kept in memory only
- Upcoming ATLAS reminders can be read or cancelled; reminder text remains encrypted in storage
- Meaning/define/explain requests and ordinary questions use Groq with recent conversation
  context
- Home-screen ATLAS microphone widget; tapping it opens a focused voice screen and immediately
  starts user-initiated voice recognition. Add it by long-pressing the home screen and choosing
  Widgets > ATLAS.
- Quick Settings tile for user-initiated voice activation
- Optional notification shortcut; tapping it opens ATLAS and then requests speech input
- Reminders delivered through Android notifications; reminder text is encrypted until delivery

BUILD
Every push triggers the Android build workflow; pull requests targeting main/master also run it.
It can also be started manually from the Actions tab. Download the ATLAS-debug-APK artifact from
the completed run. The APK output path is:
app/build/outputs/apk/debug/app-debug.apk

The project uses Android Gradle Plugin 8.13.2, Gradle 8.13, Java 17, and Android SDK 36
(Android 16). It has no third-party runtime dependencies. Groq keys are encrypted locally with
Android Keystore and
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
Calling a contact requests Contacts permission and opens the system dialer for confirmation;
ATLAS does not place calls directly or act as the default phone app for incoming-call control.
WhatsApp message commands prefill the WhatsApp share
composer but never send without user confirmation. Reading notifications requires the user to
enable ATLAS in Android's notification-access settings and only includes notifications received
after access is enabled. Alarm commands hand off to the installed alarm app. Android does not
permit an ordinary app to take silent screenshots or continuously listen for a wake word while
backgrounded; the home-screen widget starts recognition only after the user taps it. Android
requires explicit user permission for microphone, contacts, camera/flashlight, notification
posting, and notification reading, and may delay non-exact reminders to conserve battery.

SIGNING
Configure these repository Actions secrets to keep the same signing certificate across builds:
- ATLAS_DEBUG_KEYSTORE_BASE64: the Base64 text of the private atlas-debug.keystore file
- ATLAS_DEBUG_KEYSTORE_PASSWORD: the password for that keystore

Add them in the repository at Settings > Secrets and variables > Actions > New repository secret.
Keep the keystore and password files separate and private. Never commit or share either value in
source code, issues, or workflow logs. On main/master pushes, configured secrets sign the APK permanently. Other branches build an
installable debug APK with the runner's temporary Android debug key; that APK cannot update an
install signed with another certificate and may require uninstalling before a later CI build can
be installed.
The workflow verifies APK signature, integrity, package name, min/target SDK, and (when configured)
the permanent certificate fingerprint before publishing the artifact. Release builds should use
the permanent signing credentials.

The supplied background image was not present in the repository or uploaded project files.
The home screen therefore uses original vector artwork and layered navy/blue gradients instead.
