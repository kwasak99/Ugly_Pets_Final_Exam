package com.uglypets.app

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.android.volley.RequestQueue
import com.android.volley.Request
import com.android.volley.Response
import com.android.volley.TimeoutError
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.Executors

/** What went wrong, in words fit to show the user (M5). */
class ApiError(val message: String, val unauthorized: Boolean = false)

/**
 * M3: all API calls. Volley runs the HTTP work on its own background threads and
 * delivers the callbacks on the main thread. Reading the chosen photo from disk is also
 * done on a background executor, never on the main thread.
 */
object ApiClient {
    private const val MAX_PHOTO_BYTES = 5 * 1024 * 1024
    private const val NETWORK_ERROR = "Can't reach the server. Check your connection and try again."
    private const val BAD_RESPONSE = "The server sent an unexpected response."

    private var queue: RequestQueue? = null
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun queue(context: Context): RequestQueue =
        queue ?: Volley.newRequestQueue(context.applicationContext).also { queue = it }

    // ---- Accounts ----
    fun register(
        context: Context, username: String, password: String,
        onOk: (token: String, username: String) -> Unit, onError: (ApiError) -> Unit,
    ) = authCall(context, "/api/auth/register", username, password, onOk, onError)

    fun login(
        context: Context, username: String, password: String,
        onOk: (token: String, username: String) -> Unit, onError: (ApiError) -> Unit,
    ) = authCall(context, "/api/auth/login", username, password, onOk, onError)

    private fun authCall(
        context: Context, path: String, username: String, password: String,
        onOk: (String, String) -> Unit, onError: (ApiError) -> Unit,
    ) {
        val body = JSONObject().put("username", username).put("password", password)
        jsonCall(context, Request.Method.POST, path, body, authorized = false, onError = onError) { json ->
            onOk(json.getString("token"), json.getJSONObject("user").getString("username"))
        }
    }

    // ---- Pets ----
    fun getFeed(context: Context, onOk: (List<Pet>) -> Unit, onError: (ApiError) -> Unit) =
        jsonCall(context, Request.Method.GET, "/api/pets", null, true, onError) { json ->
            onOk(parsePets(json))
        }

    fun getLeaderboard(context: Context, onOk: (List<Pet>) -> Unit, onError: (ApiError) -> Unit) =
        jsonCall(context, Request.Method.GET, "/api/leaderboard", null, true, onError) { json ->
            onOk(parsePets(json))
        }

    fun vote(context: Context, petId: Int, onOk: (Pet) -> Unit, onError: (ApiError) -> Unit) =
        jsonCall(context, Request.Method.PUT, "/api/pets/$petId/vote", null, true, onError) { json ->
            onOk(Pet.fromJson(json))
        }

    /** Uploads a new pet. The photo is read and checked off the main thread first. */
    fun addPet(
        context: Context, name: String, photo: Uri,
        onOk: (Pet) -> Unit, onError: (ApiError) -> Unit,
    ) {
        val app = context.applicationContext
        io.execute {
            val prepared = try {
                readPhoto(app, photo)
            } catch (e: Exception) {
                main.post { onError(ApiError("Couldn't read that photo. Please pick another.")) }
                return@execute
            }
            if (prepared.error != null) {
                main.post { onError(ApiError(prepared.error)) }
                return@execute
            }
            main.post {
                val request = MultipartRequest(
                    url = ApiConfig.BASE_URL + "/api/pets",
                    fields = mapOf("name" to name),
                    fileField = "photo",
                    fileName = if (prepared.mime == "image/png") "photo.png" else "photo.jpg",
                    fileMime = prepared.mime!!,
                    fileBytes = prepared.bytes!!,
                    extraHeaders = authHeaders(app),
                    listener = Response.Listener { json ->
                        try { onOk(Pet.fromJson(json)) } catch (e: JSONException) { onError(ApiError(BAD_RESPONSE)) }
                    },
                    errorListener = Response.ErrorListener { onError(toApiError(it)) },
                )
                queue(app).add(request)
            }
        }
    }

    private class PreparedPhoto(val bytes: ByteArray?, val mime: String?, val error: String?)

    private fun readPhoto(context: Context, uri: Uri): PreparedPhoto {
        val mime = context.contentResolver.getType(uri)
        if (mime != "image/jpeg" && mime != "image/png") {
            return PreparedPhoto(null, null, "Photos must be JPEG or PNG.")
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            // Read at most one byte over the limit so a huge file is never fully loaded.
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (out.size() <= MAX_PHOTO_BYTES) {
                val n = input.read(buffer, 0, minOf(buffer.size, MAX_PHOTO_BYTES + 1 - out.size()))
                if (n < 0) break
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        } ?: return PreparedPhoto(null, null, "Couldn't read that photo. Please pick another.")
        if (bytes.size > MAX_PHOTO_BYTES) {
            return PreparedPhoto(null, null, "Photos must be 5 MB or smaller.")
        }
        return PreparedPhoto(bytes, mime, null)
    }

    // ---- Plumbing ----
    private fun parsePets(json: JSONObject): List<Pet> {
        val items = json.getJSONArray("items")
        return List(items.length()) { Pet.fromJson(items.getJSONObject(it)) }
    }

    private fun authHeaders(context: Context): Map<String, String> {
        val token = Session(context).token
        return if (token != null) mapOf("Authorization" to "Bearer $token") else emptyMap()
    }

    private fun jsonCall(
        context: Context, method: Int, path: String, body: JSONObject?, authorized: Boolean,
        onError: (ApiError) -> Unit, onOk: (JSONObject) -> Unit,
    ) {
        val app = context.applicationContext
        val headers = if (authorized) authHeaders(app) else emptyMap()
        val request = object : JsonObjectRequest(
            method, ApiConfig.BASE_URL + path, body,
            Response.Listener { json ->
                // A malformed reply becomes an error message instead of a crash (M5).
                try { onOk(json) } catch (e: JSONException) { onError(ApiError(BAD_RESPONSE)) }
            },
            Response.ErrorListener { onError(toApiError(it)) },
        ) {
            override fun getHeaders(): MutableMap<String, String> = HashMap(headers)
        }
        request.setShouldCache(false)
        if (method != Request.Method.GET) {
            // Only GETs may be retried automatically.
            request.retryPolicy = com.android.volley.DefaultRetryPolicy(10_000, 0, 1f)
        }
        queue(app).add(request)
    }

    private fun toApiError(e: VolleyError): ApiError {
        val response = e.networkResponse
        if (response != null) {
            val serverMessage = try {
                JSONObject(String(response.data, Charsets.UTF_8)).getString("error")
            } catch (_: Exception) {
                null
            }
            return ApiError(
                serverMessage ?: "The server had a problem (error ${response.statusCode}).",
                unauthorized = response.statusCode == 401,
            )
        }
        return if (e is TimeoutError) ApiError("The server took too long to respond. Please try again.")
        else ApiError(NETWORK_ERROR)
    }
}
