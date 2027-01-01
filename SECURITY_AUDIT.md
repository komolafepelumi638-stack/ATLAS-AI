# ATLAS Android release security audit

## Scope and evidence

Audited the release APK from GitHub Actions run
[53118433290](https://github.com/komolafepelumi638-stack/ATLAS-AI/actions/runs/53118433290),
built from commit `be4d538700bd5b715d7e58001ec62ed6c4d6c6a0` on
`copilot/atlas-current-source-api36`. The APK is 61,573 bytes with SHA-256
`39d9a4e085262f1da03228017088ce29f4311be4c8f29340420631bfa3e75640`.
The manifest and signing details below were read from that APK, not inferred
only from the source manifest.

This is a static review of the APK and corresponding source/build configuration.
No Android device or emulator was available, so installation and the Play
Protect verdict were not tested. Static evidence cannot establish why Google's
reputation or malware classifiers blocked this particular file.

## Summary

No definite malware behavior or single permission that explains the block was
identified. The strongest items worth understanding in a Play Protect
investigation are the notification-listener capability, special access to
change system settings, visibility of installed launcher apps, and the
self-issued signing certificate's distribution/reputation. These are potential
signals, not proven causes.

The source implements the documented assistant features: voice input, optional
notification reading, reminders, contact lookup, flashlight control, app
shortcuts, and Groq chat. No code change or feature removal is recommended on
this evidence alone.

## Packaged permissions and sensitive access

The merged APK declares exactly these permissions:

| Permission | Observed use | Assessment |
|---|---|---|
| `android.permission.INTERNET` | HTTPS Groq chat requests; opening Google/Chrome fallback URLs uses external activities. | Required for online answers. Requests go to the fixed `api.groq.com` endpoint; cleartext traffic is disabled. User prompts and recent chat context are sent to Groq when asking an online question. |
| `android.permission.RECORD_AUDIO` | Android `SpeechRecognizer`, started by TALK or a user-tapped voice shortcut/widget/tile. | Sensitive but feature-related and requested at the time voice input is used. Recognition is cancelled/destroyed when the activity stops; no background microphone service or wake-word listener was found. Speech recognition may be handled by the device's recognition provider. |
| `android.permission.ACCESS_NETWORK_STATE` | Checks whether the active network is validated before reporting connectivity. | Read-only and feature-related. |
| `android.permission.CAMERA` | Requests permission before toggling the flashlight through `CameraManager.setTorchMode`. | Sensitive, but the inspected code uses the camera API for torch availability/control and does not capture images. The separate Camera shortcut launches an external camera activity. |
| `android.permission.POST_NOTIFICATIONS` | Posts reminders and an optional tap-to-talk notification. | Requested only when creating a reminder or enabling that shortcut on Android 13+. |
| `android.permission.READ_CONTACTS` | Searches contact display names and numbers after a user asks to call a named contact. | Sensitive but feature-related and requested on demand. ATLAS opens `ACTION_DIAL`; it does not place calls itself. |
| `com.android.alarm.permission.SET_ALARM` | Declared for the alarm feature, which opens the system alarm app using `AlarmClock.ACTION_SET_ALARM` and leaves confirmation to that app. | Related to the advertised alarm hand-off. |
| `android.permission.WRITE_SETTINGS` | Checks `Settings.System.canWrite` and, only for a user-requested brightness change, opens Android's `ACTION_MANAGE_WRITE_SETTINGS` screen. | Special access with broad system-setting capability; the observed use is limited to screen brightness. It is not silently granted by the manifest. This is a plausible sensitivity signal, not evidence of the Play Protect cause. |

Both camera and microphone hardware features are marked `required="false"`.
The APK does not declare `QUERY_ALL_PACKAGES`, location, SMS, call-log,
contacts-writing, accessibility, overlay, boot-start, or package-install
permissions.

## Components and package visibility

The packaged APK contains these components:

| Component | Exported | Protection / behavior |
|---|---:|---|
| `MainActivity` | Yes | Expected public launcher activity; only the `MAIN`/`LAUNCHER` filter is present. |
| `VoiceActivationActivity` | No | Internal voice screen. |
| `AtlasWidgetProvider` | Yes | Widget update receiver; it updates widget views and creates app-owned immutable `PendingIntent`s. |
| `AtlasQuickSettingsTileService` | Yes | Quick Settings tile service protected by `BIND_QUICK_SETTINGS_TILE`, a system binding permission. |
| `ReminderReceiver` | No | Internal reminder delivery receiver. |
| `AtlasNotificationListener` | Yes | Notification listener protected by `BIND_NOTIFICATION_LISTENER_SERVICE`; Android mediates user-granted notification access. |

No other exported activities, services, or receivers were found. The widget
receiver's exported status is needed for system widget broadcasts; its observed
handler only updates widget UI. The notification listener is intentionally
exported as a system-bound service, not an unrestricted app API.

The manifest has explicit `<queries>` entries for launcher apps and speech/TTS
services. It also declares a `MAIN`/`LAUNCHER` query so ATLAS can find installed
launcher apps by visible label for its user-requested “open app” feature. This
does increase installed-app visibility and may be privacy/reputation-sensitive,
but the inspected code uses the results locally to launch the selected app; no
installed-app inventory is sent to Groq.

## Notification and microphone behavior

`AtlasNotificationListener` ignores ATLAS's own notifications and keeps at most
five other notification title/body summaries (up to 300 characters each) in a
static in-memory queue. `MainActivity` reads up to three summaries only for an
explicit “read notifications” command. The implementation does not persist
those summaries or send them directly to Groq. Reading them aloud requires the
user to enable ATLAS in Android's notification-access settings; this is a
high-sensitivity feature and a plausible Play Protect review signal.

Voice recognition is initiated by a visible TALK button or by opening the
internal voice screen through a tapped widget, Quick Settings tile, or optional
notification shortcut. The activity requests microphone permission as needed
and stops recognition when the activity stops. No always-on or background audio
capture implementation was found.

## Signing and APK integrity

`apksigner verify --verbose --print-certs` on the downloaded APK reported:

| Scheme | Verified |
|---|---:|
| V1 (JAR signing) | Yes |
| V2 (APK Signature Scheme v2) | Yes |
| V3 (APK Signature Scheme v3) | No |
| V4 (APK Signature Scheme v4) | No |

The artifact is a standalone APK with no `.idsig` sidecar; V4 is optional for
this distribution form. V1 and V2 verification succeeded. `apksigner` emitted
warnings that two AGP metadata entries under `META-INF/` are not individually
covered by V1 JAR signing; the APK is V2-signed, which covers the APK contents.
Those are build metadata warnings, not evidence of a modified application
payload.

The signer certificate SHA-256 fingerprint is:

`0E:4D:04:8D:29:15:BD:97:53:33:85:67:73:FA:43:E6:DD:77:F2:B1:47:16:D0:63:ED:3D:E9:AA:C7:A2:55:8F`

Its subject and issuer are both `CN=ATLAS, OU=Personal Assistant, O=ATLAS,
L=Local, ST=Local, C=US` (self-issued), using a 3072-bit RSA key. The successful
CI job independently compared the APK fingerprint to the fingerprint read from
the configured persistent keystore and recorded the same SHA-256 value. This
confirms signing-key continuity for this artifact, not publisher identity or
Play Protect reputation. A locally/self-issued certificate with little
distribution history is a plausible reputation factor, but there is no evidence
here that it caused the block.

The APK reports package `com.atlas.assistant`, version `1.0` / version code
`1`, min SDK 23 and target SDK 36.

## V3 signing follow-up

The existing `atlasPermanent` signing configuration supports V3 with the
repository's Android Gradle Plugin 8.13.2. V1 and V2 remain explicitly enabled,
and V3 is now explicitly enabled on that same signing configuration. This
changes the APK signature block, not the signing key or app code. Devices before
Android 9 can continue to verify the APK with V2 or V1; Android 16 supports V3.
V4 remains disabled: it is optional for this standalone APK and normally uses a
separate `.idsig` file for incremental installation.

The release build and the scheme verifier passed in
[GitHub Actions run 53122131620](https://github.com/komolafepelumi638-stack/ATLAS-AI/actions/runs/53122131620)
for commit `bd025bb04fcb8842ffa2d6a44d8024c50c94898a`. The uploaded
`ATLAS-release-APK` artifact is 65,674 bytes with SHA-256
`eb595efe2b2e7520b4ac4c1857a255dca78eafe30abaa0b093344bf1af92566e`.

| Scheme | Verified |
|---|---:|
| V1 (JAR signing) | Yes |
| V2 (APK Signature Scheme v2) | Yes |
| V3 (APK Signature Scheme v3) | Yes |
| V4 (APK Signature Scheme v4) | No |

`apksigner` verification of the downloaded artifact independently reported the
same scheme results. Its signer SHA-256 is still
`0E:4D:04:8D:29:15:BD:97:53:33:85:67:73:FA:43:E6:DD:77:F2:B1:47:16:D0:63:ED:3D:E9:AA:C7:A2:55:8F`;
the CI job also checked it against the certificate in the configured
persistent keystore. The artifact reports min SDK 23 and target SDK 36.

The workflow's `testDebugUnitTest` task succeeded, but Gradle reported
`testDebugUnitTest NO-SOURCE`: this repository currently has no unit-test
sources. The release build, certificate comparison, all four signature-scheme
assertions, package/SDK/permission checks, and artifact upload succeeded.
Signing credentials remained in GitHub Actions secrets and were not printed.

This update establishes V3 signing support and verifies the new artifact; it
does not establish that V3 was the cause of the earlier Play Protect warning or
that Play Protect will accept the new APK. No installation test or Play Protect
verdict is available.

## Libraries and behavior review

`app/build.gradle` declares no runtime dependencies. The APK contains no bundled
`.jar`, `.aar`, or native `.so` libraries; the DEX payload is the ATLAS app.
The reviewed app code uses Android platform APIs and `org.json`.

The only direct application network client found sends chat requests to
`https://api.groq.com/openai/v1/chat/completions`, disables redirects, sets
timeouts, and caps response size. The user-provided Groq key is encrypted with
Android Keystore AES-GCM before local storage. No dynamic code loading,
shell/process execution, accessibility service, silent screenshot, automatic
calling, automatic message sending, or cleartext network path was found.
WhatsApp messages are prepared in its composer for user review; calls are handed
to the dialer for confirmation.

## Potential Play Protect factors and limits

1. **Notification access:** the listener can inspect notification contents
   across apps after a separate user grant. This is the most privacy-sensitive
   capability in the manifest/components and a plausible heuristic signal, but
   the code's observed scope is limited as described above.
2. **System settings access:** `WRITE_SETTINGS` permits sensitive access after
   the user explicitly enables it; the code uses it for brightness only.
3. **Installed-app visibility:** the launcher query can enumerate apps visible
   to ATLAS. It supports the app-launch-by-name feature and is not transmitted
   in the inspected code.
4. **Signing/distribution reputation:** the signature is valid and matches the
   configured persistent key, but continuity alone does not establish a
   recognized publisher or trusted distribution history.
5. **Sensitive runtime permissions:** microphone, contacts, camera/torch, and
   notification posting are used on demand for corresponding user-facing
   features; no evidence showed an unrelated or covert use.

These are candidates for investigation, not findings that any one permission
or component caused a block. To attribute the actual verdict, retain the exact
Play Protect warning text and device/build details and submit the APK hash and
signing fingerprint through Google's supported Play Protect appeal/review
process. Do not disable Play Protect or weaken Android protections.

**Installation status:** not tested. No fix is claimed.
