package de.jeanlucmakiola.clockula.interop

import android.content.Intent
import de.jeanlucmakiola.clockula.domain.interop.AlarmClockContract
import de.jeanlucmakiola.clockula.domain.interop.IntentExtras

/** `Intent` → [IntentExtras]: the contract's keys only, types kept intact (M9 D4). */
object IntentExtrasReader {
    /** Only `AlarmClockContract.EXTRA_KEYS` are lifted. Never throws. */
    @Suppress("DEPRECATION")
    fun read(intent: Intent): IntentExtras {
        // `Bundle.get` is the only API that returns a heterogeneous value with
        // its type intact. The typed getters hide "wrong type" behind a default
        // and cannot tell it from "absent" — which is precisely the distinction
        // this boundary is about (D4). The unbundling itself is guarded: a
        // Parcelable an unrelated app sent can fail to unmarshal.
        val extras = runCatching { intent.extras }.getOrNull() ?: return IntentExtras.EMPTY
        val values = AlarmClockContract.EXTRA_KEYS
            .filter { runCatching { extras.containsKey(it) }.getOrDefault(false) }
            .associateWith { runCatching { extras.get(it) }.getOrNull() }
        return IntentExtras(values)
    }
}
