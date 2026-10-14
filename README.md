# BewerbsTimer (Kotlin Multiplatform)

Stopwatch app for the BewerbsTimer ESP32 (`bewerbs-timer-firmware`): Android, iOS and desktop (Linux/Windows/macOS)
from one Compose Multiplatform code base. Native rewrite of the Expo app `bewerbs-timer-app`, with identical
behaviour; the design is pure white / pure black with the red logo, plus a System/Hell/Dunkel theme setting.

## Layout

| Module | Contents |
|---|---|
| `shared/` | All logic and UI. `protocol/` (ESP JSON protocol), `timer/TimerController` (WebSocket, acks/retries, RTT correction, preroll sync, standalone mode), `timer/StartSequencer` (start signal), `settings/`, `ui/`. Platform code in `androidMain` / `iosMain` / `desktopMain`. |
| `androidApp/` | Android app (`com.jakld.bewerbstimerapp`; debug builds get `.dev`). |
| `desktopApp/` | Desktop app and installers. |
| `iosApp/` | Xcode wrapper (SwiftUI host for `MainViewController`). |
| `fakeEsp/` | Stand-in for the ESP firmware, for testing without hardware. |

## How timing works

**With an ESP connected, the ESP is the source of truth; without one, the phone is** — decided once at Start
(`runSource` in `TimerController`) and kept until Stopp/Reset.

- **ESP run:** the ESP timestamps start and stop (`esp_timer`, µs) when the command or button press reaches it and
  stores the raw `elapsed_us`. The phone's ticking readout starts immediately on the phone clock but is *cosmetic
  only*; on stop it is replaced by the ESP result:

  ```
  result = elapsed_us (ESP) + startCorrection − stopCorrection
  ```

  A command from the app reaches the ESP ~RTT/2 late, so its start gets +RTT/2 and its stop −RTT/2. RTT is measured
  on the command's own ack; for a retried command (no ack after 800 ms, max. 3 attempts) the lowest ping RTT of the
  connection is used instead. Start/stop via the **ESP button** is timestamped at the press itself — no correction,
  the most exact way to stop. The correction only affects what the phone shows; the ESP keeps its raw value.
- **Start signal:** the phone plays the sound and sends `start` when it ends (the ESP waits in ARMING so its button
  can abort). The button press on the ESP (`armRequest`) runs the same sequence. Aborting is possible from the app
  and from the ESP button at any time.
- **Standalone run** (no ESP at Start): the phone's monotonic clock is authoritative for the whole run; an ESP that
  connects meanwhile is ignored until Stopp/Reset.
- **Rejoining a running ESP** (app reopened): the readout resumes from the `state` snapshot (`now − startTs` + RTT/2).
- **Connection lost during an ESP run:** the ESP keeps timing (its button still stops exactly); Stopp on the phone
  then only gives an uncorrected best-effort local result.
- **"Startsignal" setting:** the ESP holds the authoritative copy (its button depends on it); the app pushes its
  value on every connect and change and shows it as synced only once the ESP confirms.

**History** (Einstellungen → Verlauf): every finished run is saved automatically with its result, date/time and
source (ESP or local), filterable by date and deletable one by one or all at once. It is stored per device in a JSON
file in the app's data directory, and runs are only recorded while the app is running — the ESP keeps no history.
Runs stopped via the ESP button are recorded too as long as the app is connected.

RTT/2 assumes symmetric latency — on the ESP's own access point that is off by a few ms at most, but it remains an
estimate; only ESP-button timestamps are exact.

## Build & run

```bash
./gradlew :shared:desktopTest            # unit tests + headless UI renders (shared/build/screenshots)
./gradlew :androidApp:assembleDebug      # androidApp/build/outputs/apk/debug
./gradlew :desktopApp:run
./gradlew :desktopApp:packageDeb         # .deb here; packageMsi on Windows, packageDmg on macOS
```

**Release APK** — to install as an update over the existing Expo app it must be signed with the EAS key
(`eas credentials` → download the keystore). Put it next to a `keystore.properties` (gitignored):

```properties
storeFile=bewerbstimer.jks
storePassword=…
keyAlias=…
keyPassword=…
```

then `./gradlew :androidApp:assembleRelease`. Without it the release APK is unsigned.

**iOS** (needs a Mac with Xcode): open `iosApp/iosApp.xcodeproj`, set `TEAM_ID` in `iosApp/Configuration.xcconfig`,
run. The Xcode build phase calls `./gradlew :shared:embedAndSignAppleFrameworkForXcode`. On Linux,
`./gradlew :shared:compileKotlinIosArm64` type-checks the iOS sources (no linking).

## Testing without the ESP

```bash
./gradlew :fakeEsp:run --console=plain   # ws://0.0.0.0:8080/ws; stdin: b = button, l = long press, m = mute, q = quit
./gradlew :desktopApp:run -PwsUrl=ws://127.0.0.1:8080/ws
adb shell am start -n com.jakld.bewerbstimerapp.dev/com.jakld.bewerbstimer.android.MainActivity --es wsUrl ws://10.0.2.2:8080/ws
```

The Android `wsUrl` extra is honoured by debug builds only.

## CI

`.github/workflows/build.yml` runs the unit tests on every push and pull request. Pushing a tag `vX.Y.Z`
additionally builds the Android APKs (debug + release), Linux `.deb` and Windows `.msi` with version `X.Y.Z` and
publishes them as a GitHub release. "Run workflow" in the Actions tab builds everything without releasing
(downloadable from the run's artifacts).

For a signed release APK, add the repository secrets `ANDROID_KEYSTORE_BASE64` (`base64 -w0 your.jks`),
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`; otherwise it is built unsigned.
