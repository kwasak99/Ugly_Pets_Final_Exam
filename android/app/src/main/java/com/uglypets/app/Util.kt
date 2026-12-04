package com.uglypets.app

import android.app.Activity
import android.content.Intent
import android.widget.Toast

/** True once the screen is gone; late network replies must not touch it (M5). */
fun Activity.isGone(): Boolean = isFinishing || isDestroyed

fun Activity.goToLogin(message: String? = null) {
    Session(this).clear()
    if (message != null) Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
    startActivity(
        Intent(this, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )
    finish()
}

/**
 * Shows an API error as a toast. An expired or rejected token sends the user back to
 * sign in. Returns the error message so a screen can also show it inline.
 */
fun Activity.showApiError(error: ApiError): String {
    if (isGone()) return error.message
    if (error.unauthorized) {
        goToLogin("Your session has ended. Please sign in again.")
    } else {
        Toast.makeText(this, error.message, Toast.LENGTH_LONG).show()
    }
    return error.message
}

fun votesLabel(count: Int): String = if (count == 1) "1 ugly vote" else "$count ugly votes"
