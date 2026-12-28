package com.mivqo.admin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AdminSession(val accessToken: String, val refreshToken: String, val userId: String, val email: String?)

class SupabaseApi(private val store: SessionStore) {
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val apiKey = BuildConfig.SUPABASE_KEY
    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    @Volatile private var session: AdminSession? = null

    private suspend fun call(path: String, method: String = "GET", body: String? = null, token: String? = session?.accessToken, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(base + path).header("apikey", apiKey).header("Accept", "application/json")
            if (token != null) builder.header("Authorization", "Bearer " + token)
            headers.forEach { (key, value) -> builder.header(key, value) }
            val requestBody = body?.toRequestBody(jsonType)
            when (method) {
                "POST" -> builder.post(requestBody ?: "".toRequestBody(jsonType))
                "PATCH" -> builder.patch(requestBody ?: "".toRequestBody(jsonType))
                "DELETE" -> builder.delete(requestBody)
                else -> builder.get()
            }
            client.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = try { JSONObject(text).optString("message").ifBlank { JSONObject(text).optString("msg") } } catch (_: Exception) { "" }
                    throw IOException(message.ifBlank { "Server error: HTTP " + response.code })
                }
                text
            }
        }

    private suspend fun completeAuth(path: String, payload: JSONObject): AdminSession {
        val result = JSONObject(call(path, "POST", payload.toString(), token = null))
        val access = result.getString("access_token")
        val refresh = result.getString("refresh_token")
        val user = result.optJSONObject("user") ?: JSONObject(call("/auth/v1/user", token = access))
        val next = AdminSession(access, refresh, user.getString("id"), user.optString("email").takeIf { it.isNotBlank() })
        session = next
        store.save(refresh, next.userId)
        ensureAdmin()
        return next
    }

    suspend fun signIn(email: String, password: String): AdminSession =
        completeAuth("/auth/v1/token?grant_type=password", JSONObject().put("email", email).put("password", password))

    suspend fun restoreSession(): AdminSession? {
        val saved = store.read() ?: return null
        val refresh = saved.optString("refresh_token")
        if (refresh.isBlank()) return null
        return try {
            completeAuth("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh))
        } catch (_: Exception) {
            session = null
            store.clear()
            null
        }
    }

    private suspend fun ensureAdmin() {
        val uid = session?.userId ?: throw IOException("Please sign in again.")
        val rows = JSONArray(call("/rest/v1/admins?select=user_id&user_id=eq." + uid))
        if (rows.length() == 0) {
            signOut()
            throw IOException("This account is not authorized as a MIVQO admin.")
        }
    }

    suspend fun signOut() {
        val token = session?.accessToken
        try { if (token != null) call("/auth/v1/logout", "POST", "{}", token) } catch (_: Exception) { }
        session = null
        store.clear()
    }

    private suspend fun ensureSession() {
        if (session == null && restoreSession() == null) throw IOException("Your session expired. Please log in again.")
    }

    suspend fun get(path: String): String { ensureSession(); return call(path) }
    suspend fun post(path: String, body: JSONObject): String {
        ensureSession()
        return call(path, "POST", body.toString(), headers = mapOf("Prefer" to "return=representation"))
    }
    suspend fun patch(path: String, body: JSONObject): String {
        ensureSession()
        return call(path, "PATCH", body.toString(), headers = mapOf("Prefer" to "return=representation"))
    }
    suspend fun delete(path: String) { ensureSession(); call(path, "DELETE") }

    suspend fun products() = JSONArray(get("/rest/v1/products?select=*&order=created_at.desc"))
    suspend fun orders() = JSONArray(get("/rest/v1/orders?select=*&order=created_at.desc&limit=250"))
    suspend fun categories() = JSONArray(get("/rest/v1/categories?select=*&order=name.asc"))
    suspend fun visits() = JSONArray(get("/rest/v1/site_visits?select=id&limit=1000"))
    fun productPath(id: String) = "/rest/v1/products?id=eq." + id
    fun orderPath(id: String) = "/rest/v1/orders?id=eq." + id
}
