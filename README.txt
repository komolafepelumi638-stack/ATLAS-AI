ATLAS Android app

WHAT IT INCLUDES
- Dark ATLAS dashboard
- Groq online chat using openai/gpt-oss-120b
- Voice input using Android speech recognition
- Spoken replies using Android TextToSpeech
- Buttons to launch WhatsApp, YouTube, Instagram, TikTok, Chrome, Facebook, Gmail, Telegram
- Button to open Android Settings
- On-device entry/storage of the Groq API key
- Offline voice and text commands for local time/date, greetings, identity, status, help, app
  shortcuts, and exiting ATLAS
- Meaning-of requests are answered by Groq; ordinary questions continue to use Groq chat

BUILD
Push to main/master or run the "Build ATLAS APK" workflow from the Actions tab. Download the
ATLAS-debug-APK artifact from the completed workflow run. The APK is at:
app/build/outputs/apk/debug/app-debug.apk

The project uses Android Gradle Plugin 8.6.1, Gradle 8.7, Java 17, and Android SDK 35. It has
no third-party runtime dependencies. The Groq API key is entered on-device and stored in app
preferences; a key used by a client app can still be extracted. Do not ship a personal key in a
public release; use a secure backend. Voice input requires an available speech recognition
service and microphone permission. Time/date commands use the device's local clock and work
offline. The assistant addresses its primary user as Boss. App shortcuts only open apps
installed on the device.
