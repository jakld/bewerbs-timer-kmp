# BewerbsTimer (Kotlin Multiplatform)

![bewerbstimer-banner-schwarz](./bewerbstimer-banner-weiss.svg)

Stopwatch for fire brigade competition ("Bewerb") training, with a start signal, a run history and an optional
ESP32 timer with a push button ([bewerbs-timer-firmware](https://github.com/jakld/bewerbs-timer-firmware)). It also
works without the ESP32. One Compose Multiplatform code base for Android, iOS, desktop (Linux/Windows/macOS) and web;
the app's language is German.

**Get it:** [releases](https://github.com/jakld/bewerbs-timer-kmp/releases/latest) (Android APK, Linux `.deb`, Windows
`.msi`) or the [web app](https://jakld.github.io/bewerbstimer-web/). iOS builds but has not been tested on a device.

## Layout

| Module | Contents |
|---|---|
| `shared/` | All logic and UI. `protocol/` (ESP JSON protocol), `timer/TimerController` (WebSocket, acks/retries, RTT correction, preroll sync, standalone mode), `timer/StartSequencer` (start signal), `settings/`, `ui/`. Platform code in `androidMain` / `iosMain` / `desktopMain`. |
| `androidApp/` | Android app (`com.jakld.bewerbstimerapp`; debug builds get `.dev`). |
| `desktopApp/` | Desktop app and installers. |
| `webApp/` | Web app (Kotlin/Wasm, installable PWA with offline cache); deployed to https://jakld.github.io/bewerbstimer-web/. |
| `iosApp/` | Xcode wrapper (SwiftUI host for `MainViewController`). |
| `fakeEsp/` | Stand-in for the ESP firmware, for testing without hardware. |
| `branding/` | App logo (`logo.svg` + transparent `logo.png` export) and `generate_icons.py`, which writes every icon from it. |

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
./gradlew :webApp:webDist                # web app incl. service worker → webApp/build/web
```

**Release APK** — Android only installs updates signed with the same key. Put your keystore next to a
`keystore.properties` (both gitignored):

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
./gradlew :fakeEsp:run --console=plain   # ws://0.0.0.0:8080/ws; stdin: b = button, l = long press, m = mute, v 3650 = battery mV, q = quit
./gradlew :desktopApp:run -PwsUrl=ws://127.0.0.1:8080/ws
adb shell am start -n com.jakld.bewerbstimerapp.dev/com.jakld.bewerbstimer.android.MainActivity --es wsUrl ws://10.0.2.2:8080/ws
```

The Android `wsUrl` extra is honoured by debug builds only.

## Web app

https://jakld.github.io/bewerbstimer-web/ — open it once with internet, install it (Chrome: menu → „App
installieren“; iPhone: Share → „Zum Home-Bildschirm“), then it starts offline too, e.g. on the ESP's Wi-Fi.

- **The ESP connection only works in the installed app.** A browser tab never connects: an unencrypted
  `ws://` connection from an HTTPS page makes Chrome mark the site „nicht sicher“, and such a site can no
  longer be installed. In the tab the app works as a standalone stopwatch and offers installing.
- On the first connection Chrome asks for **local network access** — allow it.
- If Chrome says „Diese App kann nicht installiert werden“: Chrome settings → Website-Einstellungen → Alle
  Websites → `jakld.github.io` → „Löschen & zurücksetzen“, then open the page again. (All GitHub Pages of the
  account share this origin, including its permissions and the „nicht sicher“ marking.)
- Tested with Chrome on Android. On iPhone/Safari the ESP connection is probably blocked (no local-network
  exception for unencrypted connections known); the stopwatch works.
- Local testing: serve `webApp/build/web` (e.g. `python3 -m http.server -d webApp/build/web`) and open
  `http://localhost:8000/?standalone=1&esp=127.0.0.1:8080` with the fake ESP running (`standalone`/`esp` only
  work on localhost).

## Logo & icons

All icons (app header, Android launcher/themed icon/splash, iOS, desktop, web) are generated from
`branding/logo.png`. The logo's lower housing is black, so on dark backgrounds (dark theme header, Android dark
splash, iOS dark icon/launch screen) it sits unchanged on a white rounded plaque. To change the logo, replace `branding/logo.svg` and export it as a transparent PNG to
`branding/logo.png`, then run:

```bash
python3 branding/generate_icons.py
```

## CI

`.github/workflows/build.yml` runs the unit tests on every push and pull request (JVM + wasm in headless Chrome).
Pushing a tag `vX.Y.Z` additionally builds the Android APKs (debug + release), Linux `.deb`, Windows `.msi` and the
web app with version `X.Y.Z`, publishes them as a GitHub release and deploys the web app to
`jakld/bewerbstimer-web` (secret `WEB_DEPLOY_KEY`: private SSH deploy key with write access to that repo). "Run workflow" in the Actions tab builds everything without releasing
(downloadable from the run's artifacts for one day). Releases don't use Actions artifact storage (limited for
private repos): a draft release is created first, each build job uploads its files directly, and the last job
publishes it.

For a signed release APK, add the repository secrets `ANDROID_KEYSTORE_BASE64` (`base64 -w0 your.jks`),
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`; otherwise it is built unsigned.

## License

The code is licensed under [GPL-3.0](LICENSE).

**Not covered by it:** the start signal `shared/src/commonMain/composeResources/files/start.wav` is a third-party
recording; its metadata names "NÖ Landesfeuerwehrverband", "Angriffsbefehl Löschangriff" (2019). All rights remain with
its owner. The gear and delete icons are Material icons (Apache-2.0).
