package co.humanome.app.quiz

import android.app.Activity
import android.content.Context
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Asks for a rating in Google Play's own sheet, when someone has just done well: from the third round on, after a round
 * with four in five right, and at most once in four months. Google decides whether its sheet shows, so nothing in the app
 * may wait for it or speak about it.
 */
object Rating {
    private const val APART = 120L * 86_400_000

    fun isTime(rounds: Int, share: Double, last: Long, now: Long) = rounds >= 3 && share >= 0.8 && now - last > APART

    fun ask(activity: Activity, rounds: Int, share: Double) {
        val kept = activity.getSharedPreferences("rating", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!isTime(rounds, share, kept.getLong("asked", 0), now)) return
        kept.edit().putLong("asked", now).apply()
        val play = ReviewManagerFactory.create(activity)
        play.requestReviewFlow().addOnSuccessListener { if (!activity.isFinishing) play.launchReviewFlow(activity, it) }
    }
}
