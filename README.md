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
