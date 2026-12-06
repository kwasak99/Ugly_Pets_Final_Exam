package com.uglypets.app

import android.content.Context

/** M4: the signed-in user's token, kept in SharedPreferences until they sign out (A3). */
class Session(context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences("ugly_pets_session", Context.MODE_PRIVATE)


    val token: String? get() = prefs.getString(KEY_TOKEN, null)
    val username: String? get() = prefs.getString(KEY_USERNAME, null)
    val isSignedIn: Boolean get() = !token.isNullOrEmpty()


    fun save(token: String, username: String) {
        prefs.edit().putString(KEY_TOKEN, token).putString(KEY_USERNAME, username).apply()
    }


    fun clear() {
        prefs.edit().clear().apply()
    }


    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_USERNAME = "username"
    }
}