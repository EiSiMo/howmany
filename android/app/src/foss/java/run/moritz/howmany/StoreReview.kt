package run.moritz.howmany

import android.app.Activity

/**
 * Asks the user to review the app in the store it came from, returning whether it could; null as
 * this build comes from no store that can ask.
 */
val askForStoreReview: (suspend (Activity) -> Boolean)? = null
