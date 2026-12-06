package com.uglypets.app

import com.android.volley.DefaultRetryPolicy
import com.android.volley.NetworkResponse
import com.android.volley.ParseError
import com.android.volley.Request
import com.android.volley.Response
import com.android.volley.toolbox.HttpHeaderParser
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
class MultipartRequest(
    url: String,
    private val fields: Map<String, String>,
    private val fileField: String,
    private val fileName: String,
    private val fileMime: String,
    private val fileBytes: ByteArray,
    private val extraHeaders: Map<String, String>,
    private val listener: Response.Listener<JSONObject>,
    errorListener: Response.ErrorListener,
) : Request<JSONObject>(Method.POST, url, errorListener) {


    private val boundary = "----UglyPets" + System.currentTimeMillis()


    init {
        setShouldCache(false)
        // Never retry an upload automatically: a retry could create the pet twice.
        retryPolicy = DefaultRetryPolicy(30_000, 0, 1f)
    }


    override fun getHeaders(): MutableMap<String, String> = HashMap(extraHeaders)


    override fun getBodyContentType(): String = "multipart/form-data; boundary=$boundary"


    override fun getBody(): ByteArray {
        val out = ByteArrayOutputStream()
        for ((key, value) in fields) {
            out.write("--$boundary\r\n".toByteArray())
            out.write("Content-Disposition: form-data; name=\"$key\"\r\n\r\n".toByteArray())
            out.write(value.toByteArray(Charsets.UTF_8))
            out.write("\r\n".toByteArray())
        }
        out.write("--$boundary\r\n".toByteArray())
        out.write(
            "Content-Disposition: form-data; name=\"$fileField\"; filename=\"$fileName\"\r\n".toByteArray()
        )
        out.write("Content-Type: $fileMime\r\n\r\n".toByteArray())
        out.write(fileBytes)
        out.write("\r\n--$boundary--\r\n".toByteArray())
        return out.toByteArray()
    }


    override fun parseNetworkResponse(response: NetworkResponse): Response<JSONObject> = try {
        val text = String(response.data, Charsets.UTF_8)
        Response.success(JSONObject(text), HttpHeaderParser.parseCacheHeaders(response))
    } catch (e: JSONException) {
        Response.error(ParseError(e))
    }


    override fun deliverResponse(response: JSONObject) = listener.onResponse(response)
}

