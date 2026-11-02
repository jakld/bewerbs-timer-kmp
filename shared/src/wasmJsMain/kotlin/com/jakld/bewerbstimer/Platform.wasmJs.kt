@file:OptIn(ExperimentalWasmJsInterop::class)

package com.jakld.bewerbstimer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.jakld.bewerbstimer.history.HistoryStorage
import com.jakld.bewerbstimer.platform.StartSoundPlayer
import com.jakld.bewerbstimer.resources.Res
import com.russhwolf.settings.Settings
import com.russhwolf.settings.StorageSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import kotlinx.browser.localStorage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsModule
import kotlin.js.Promise

// Without this, kotlinx-datetime only knows UTC in the browser and the local time
// zone (used for the history's days) throws IllegalTimeZoneException.
@JsModule("@js-joda/timezone")
external object JsJodaTimeZoneModule

private val jsJodaTz = JsJodaTimeZoneModule

// ---- small JS helpers (the browser APIs Compose/kotlinx-browser don't wrap) ----

@JsFun(
    """() => {
  const p = new URLSearchParams(location.search);
  const local = ['localhost', '127.0.0.1'].includes(location.hostname);
  return matchMedia('(display-mode: standalone)').matches || navigator.standalone === true
    || (local && p.get('standalone') === '1');
}""",
)
private external fun jsIsInstalledApp(): Boolean

@JsFun("() => /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)")
private external fun jsIsIos(): Boolean

@JsFun("() => { const p = new URLSearchParams(location.search); return ['localhost', '127.0.0.1'].includes(location.hostname) ? p.get('esp') : null; }")
private external fun jsEspOverride(): String?

@JsFun("() => !!(window.__btInstall && window.__btInstall.event)")
private external fun jsCanInstall(): Boolean

@JsFun("(cb) => window.addEventListener('bt-installable', () => cb())")
private external fun jsOnInstallable(cb: () -> Unit)

@JsFun(
    """(cb) => {
  const s = window.__btInstall, e = s && s.event;
  if (!e) { cb(false); return; }
  s.event = null;
  e.prompt();
  e.userChoice.then((c) => cb(c.outcome === 'accepted')).catch(() => cb(false));
}""",
)
private external fun jsPromptInstall(cb: (Boolean) -> Unit)

@JsFun("() => history.pushState({ bt: true }, '')")
private external fun jsPushState()

@JsFun("() => history.back()")
private external fun jsHistoryBack()

@JsFun("(cb) => window.addEventListener('popstate', () => cb())")
private external fun jsOnPopState(cb: () -> Unit)

// Web Audio: decoded once; the context is resumed on the first tap/key (autoplay
// rule), so later playback without a gesture (the ESP button) is allowed too.
@JsFun(
    """(url) => {
  const a = window.__btAudio = window.__btAudio || {};
  const Ctx = window.AudioContext || window.webkitAudioContext;
  a.ctx = a.ctx || new Ctx();
  const unlock = () => { if (a.ctx.state !== 'running') a.ctx.resume().catch(() => {}); };
  window.addEventListener('pointerdown', unlock, { capture: true });
  window.addEventListener('keydown', unlock, { capture: true });
  return fetch(url).then((r) => r.arrayBuffer()).then((b) => a.ctx.decodeAudioData(b)).then((buf) => { a.buf = buf; return null; });
}""",
)
private external fun jsAudioLoad(url: String): Promise<JsAny?>

@JsFun(
    """(onEnded) => {
  const a = window.__btAudio;
  if (!a || !a.buf) throw new Error('audio not loaded');
  if (a.src) { a.src.onended = null; try { a.src.stop(); } catch (e) {} }
  if (a.ctx.state !== 'running') a.ctx.resume().catch(() => {});
  const s = a.ctx.createBufferSource();
  s.buffer = a.buf;
  s.connect(a.ctx.destination);
  s.onended = () => { if (a.src === s) { a.src = null; onEnded(); } };
  a.src = s;
  s.start();
}""",
)
private external fun jsAudioPlay(onEnded: () -> Unit)

@JsFun("() => { const a = window.__btAudio; if (a && a.src) { a.src.onended = null; try { a.src.stop(); } catch (e) {} a.src = null; } }")
private external fun jsAudioStop()

@JsFun(
    """() => {
  const req = () => {
    if (navigator.wakeLock && document.visibilityState === 'visible') navigator.wakeLock.request('screen').catch(() => {});
  };
  req();
  document.addEventListener('visibilitychange', req);
}""",
)
private external fun jsKeepScreenOn()

@JsFun("(color) => { let m = document.querySelector('meta[name=theme-color]'); if (m) m.setAttribute('content', color); document.documentElement.style.background = color; }")
private external fun jsSetThemeColor(color: String)

// ---- actuals ----

internal actual fun createHttpClient(): HttpClient = HttpClient(Js)

actual fun createPlatformSettings(): Settings = StorageSettings()

actual fun createHistoryStorage(): HistoryStorage = object : HistoryStorage {
    override fun read(): String? = localStorage.getItem(HISTORY_KEY)

    override fun write(text: String) = localStorage.setItem(HISTORY_KEY, text)
}

private const val HISTORY_KEY = "bewerbs-timer:history"

internal actual val ioDispatcher: CoroutineDispatcher = Dispatchers.Default

actual suspend fun loadStartSoundPlayer(): StartSoundPlayer {
    jsAudioLoad(Res.getUri("files/start.wav")).await<JsAny?>()
    return object : StartSoundPlayer {
        override val isReady = true

        override fun play(onFinished: () -> Unit) = jsAudioPlay(onFinished)

        override fun stop() = jsAudioStop()
    }
}

private object WebInstall : InstallSupport {
    private val _canPrompt = MutableStateFlow(jsCanInstall())
    override val canPrompt: StateFlow<Boolean> = _canPrompt.asStateFlow()
    override val isIos: Boolean = jsIsIos()

    init {
        jsOnInstallable { _canPrompt.value = true }
    }

    override fun prompt() = jsPromptInstall { _canPrompt.value = jsCanInstall() }
}

actual fun platformInfo(): PlatformInfo = PlatformInfo(
    isWeb = true,
    canConnectToEsp = jsIsInstalledApp(),
    // Chrome asks for local-network access while the first connection is pending.
    connectTimeoutMs = 30_000,
    install = WebInstall,
)

/**
 * Browser back (and the Android back gesture in the installed app) for the
 * app's own screens/dialogs: one history entry is kept pushed while any handler
 * is active; popping it calls the newest handler.
 */
private object WebBack {
    private val handlers = mutableListOf<() -> Unit>()
    private var pushed = false
    private var ignoreNextPop = false

    init {
        jsOnPopState { onPop() }
    }

    fun add(handler: () -> Unit) {
        handlers += handler
        sync()
    }

    fun remove(handler: () -> Unit) {
        handlers -= handler
        sync()
    }

    private fun onPop() {
        if (ignoreNextPop) {
            ignoreNextPop = false
            return
        }
        pushed = false
        handlers.lastOrNull()?.invoke()
        sync()
    }

    private fun sync() {
        if (handlers.isNotEmpty() && !pushed) {
            jsPushState()
            pushed = true
        } else if (handlers.isEmpty() && pushed) {
            // Closed in the UI: drop our now-unneeded history entry.
            pushed = false
            ignoreNextPop = true
            jsHistoryBack()
        }
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val current by rememberUpdatedState(onBack)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val handler: () -> Unit = { current() }
        WebBack.add(handler)
        onDispose { WebBack.remove(handler) }
    }
}

// ---- used by the webApp entry point ----

/** ESP address override for local testing: `?esp=127.0.0.1:8080` (only on localhost). */
fun webEspUrlOverride(): String? = jsEspOverride()?.let { "ws://$it/ws" }

/** Keeps the screen on while the app is visible (Screen Wake Lock). */
fun keepWebScreenOn() = jsKeepScreenOn()

/** Browser/system UI colour follows the app theme (white / black). */
fun setWebThemeColor(dark: Boolean) = jsSetThemeColor(if (dark) "#000000" else "#FFFFFF")
