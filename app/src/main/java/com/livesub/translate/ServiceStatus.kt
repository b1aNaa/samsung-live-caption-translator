package com.livesub.translate

import android.content.Context
import com.livesub.translate.translate.TranslateException
import com.livesub.translate.translate.TranslateException.Kind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Observable state of the accessibility service, shared with the UI and the tile. */
object ServiceStatus {
    data class State(
        /** The accessibility service is enabled and bound. */
        val connected: Boolean = false,
        /** Translation is switched on. */
        val running: Boolean = false,
    )

    private val state = MutableStateFlow(State())
    val flow: StateFlow<State> = state.asStateFlow()

    private val subtitleState = MutableStateFlow<LiveSubtitle?>(null)
    /** The subtitle line on screen right now, for the in-app preview; null when idle. */
    val subtitle: StateFlow<LiveSubtitle?> = subtitleState.asStateFlow()

    internal fun setSubtitle(value: LiveSubtitle?) {
        subtitleState.value = value
    }

    internal fun set(transform: (State) -> State) {
        synchronized(this) { state.value = transform(state.value) }
    }
}

data class LiveSubtitle(val source: String, val translation: String)

enum class StartResult { STARTED, NO_SERVICE, NO_CREDENTIALS }

/** User-facing text for a translation failure. */
fun Context.describeError(e: Throwable): String {
    if (e !is TranslateException) return e.message ?: getString(R.string.err_unknown)
    val base = getString(
        when (e.kind) {
            Kind.MissingKey -> R.string.err_missing_key
            Kind.Auth -> R.string.err_auth
            Kind.Quota -> R.string.err_quota
            Kind.RateLimit -> R.string.err_rate_limit
            Kind.Network -> R.string.err_network
            Kind.Timeout -> R.string.err_timeout
            Kind.Server -> R.string.err_server
            Kind.BadResponse -> R.string.err_bad_response
        }
    )
    // Network details matter for the custom engine ("Failed to connect to /192.168.1.5:11434").
    val detail = e.detail?.take(90)?.takeIf {
        e.kind == Kind.Server || e.kind == Kind.Auth || e.kind == Kind.Quota || e.kind == Kind.Network
    }
    return if (detail.isNullOrBlank()) base else "$base ($detail)"
}
