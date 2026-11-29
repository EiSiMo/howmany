package run.moritz.howmany

import android.app.Activity
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.takeWhile

private const val PREFERENCES = "review"
private const val COUNTS = "counts"
private const val ASKED = "asked"

/** How many photos the user counts before the app asks for a review. */
private const val COUNTS_BEFORE_ASKING = 50

/**
 * Asks the user to review the app in the store it came from, once: as they leave their fiftieth
 * count, or a later one if the store could not ask then. Leaving a count is when they are done with
 * it, so the question interrupts nothing. Does nothing in builds without a store to ask in.
 *
 * [askInStore] asks, returning whether it could; the store decides whether the user gets to see the
 * question, and does not tell.
 */
class ReviewPrompt
internal constructor(
    private val memory: Memory,
    private val askInStore: (suspend () -> Boolean)?,
) {
    constructor(
        activity: Activity
    ) : this(
        PreferencesMemory(activity.applicationContext),
        askForStoreReview?.let { ask -> { ask(activity) } },
    )

    /** What the prompt remembers across starts of the app. */
    internal interface Memory {
        /** How many photos the user has counted, until asked. */
        var counts: Int
        var asked: Boolean
    }

    /** Follows the user through [phases] of counting until it has asked, or [phases] end. */
    suspend fun follow(phases: Flow<CountPhase>) {
        val askInStore = askInStore ?: return
        // Null at first: a count that is already there, like a restored one, was counted before.
        var last: CountPhase? = null
        phases
            .distinctUntilChanged()
            .takeWhile { !memory.asked }
            .collect { phase ->
                if (last == CountPhase.Counting && phase == CountPhase.Counted) memory.counts++
                if (last == CountPhase.Counted && memory.counts >= COUNTS_BEFORE_ASKING) {
                    memory.asked = askInStore()
                }
                last = phase
            }
    }
}

private class PreferencesMemory(context: Context) : ReviewPrompt.Memory {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    override var counts: Int
        get() = preferences.getInt(COUNTS, 0)
        set(value) = preferences.edit { putInt(COUNTS, value) }

    override var asked: Boolean
        get() = preferences.getBoolean(ASKED, false)
        set(value) = preferences.edit { putBoolean(ASKED, value) }
}
