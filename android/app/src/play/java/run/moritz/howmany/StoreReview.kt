package run.moritz.howmany

import android.app.Activity
import android.util.Log
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CancellationException

private const val TAG = "StoreReview"

/**
 * Asks the user to review the app in the store it came from, returning whether it could: Play shows
 * its review sheet over the app, unless the user has reviewed the app or Play finds it too early,
 * which it does not tell.
 */
val askForStoreReview: (suspend (Activity) -> Boolean)? = ::askPlayForReview

private suspend fun askPlayForReview(activity: Activity): Boolean {
    val reviews = ReviewManagerFactory.create(activity)
    try {
        reviews.launchReview(activity, reviews.requestReview())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Like without Play, when the app was installed from elsewhere, or without a connection.
        Log.w(TAG, "Play cannot ask for a review", e)
        return false
    }
    Log.i(TAG, "Asked Play for a review")
    return true
}
