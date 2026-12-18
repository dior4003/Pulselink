package com.pulselink.app.network

import com.pulselink.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder

class ApiClient(private var baseUrl: String) {
    private val client = OkHttpClient()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    var token: String = ""

    init {
        baseUrl = baseUrl.trim().trimEnd('/')
    }

    fun updateBaseUrl(url: String) {
        baseUrl = url.trim().trimEnd('/')
    }

    fun getBaseUrl(): String = baseUrl

    fun getWsUrl(): String {
        val wsBase = baseUrl
            .replace("https://", "wss://")
            .replace("http://", "ws://")
        return "$wsBase?token=$token"
    }

    suspend fun getConfig(): ServerConfig = withContext(Dispatchers.IO) {
        val obj = get("/api/config")
        val arr = obj.optJSONArray("iceServers")
        val iceList = if (arr != null) {
            List(arr.length()) { i ->
                val item = arr.getJSONObject(i)
                IceServerConfig(
                    urls = item.getString("urls"),
                    username = item.optString("username").takeIf { it.isNotEmpty() },
                    credential = item.optString("credential").takeIf { it.isNotEmpty() }
                )
            }
        } else {
            emptyList()
        }
        ServerConfig(
            googleClientId = obj.optString("googleClientId", ""),
            database = obj.optString("database", "MySQL/MariaDB"),
            iceServers = iceList,
            version = obj.optString("version", "2.3.1"),
            minAndroidVersion = obj.optString("minAndroidVersion", "2.3.1"),
            latestApkUrl = obj.optString("latestApkUrl", "https://github.com/dior4003/Pulselink/releases/download/v2.3.1/pulselink-2.3.1.apk")
        )
    }


    suspend fun getIceServers(): List<IceServerConfig> = withContext(Dispatchers.IO) {
        val obj = get("/api/ice-servers")
        val arr = obj.optJSONArray("iceServers") ?: return@withContext emptyList()
        List(arr.length()) { i ->
            val item = arr.getJSONObject(i)
            IceServerConfig(
                urls = item.getString("urls"),
                username = item.optString("username").takeIf { it.isNotEmpty() },
                credential = item.optString("credential").takeIf { it.isNotEmpty() }
            )
        }
    }

    suspend fun login(identifier: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("identifier", identifier)
            .put("password", password)
        val obj = post("/api/auth/login", body)
        AuthResult(obj.getString("token"), parseUser(obj.getJSONObject("user")))
    }

    suspend fun register(
        displayName: String,
        email: String,
        username: String,
        phone: String,
        password: String
    ): AuthResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("displayName", displayName)
            .put("email", email)
            .put("username", username)
            .put("phone", phone)
            .put("password", password)
        val obj = post("/api/auth/register", body)
        AuthResult(obj.getString("token"), parseUser(obj.getJSONObject("user")))
    }

    suspend fun loginWithGoogle(idToken: String): AuthResult = withContext(Dispatchers.IO) {
        val body = JSONObject().put("idToken", idToken)
        val obj = post("/api/auth/google", body)
        AuthResult(obj.getString("token"), parseUser(obj.getJSONObject("user")))
    }

    suspend fun getMe(): UserProfile = withContext(Dispatchers.IO) {
        val obj = get("/api/me")
        parseUser(obj.getJSONObject("user"))
    }

    suspend fun updateMe(
        displayName: String? = null,
        username: String? = null,
        bio: String? = null,
        phone: String? = null,
        avatarColor: String? = null,
        avatarUrl: String? = null
    ): UserProfile = withContext(Dispatchers.IO) {
        val body = JSONObject()
        if (displayName != null) body.put("displayName", displayName)
        if (username != null) body.put("username", username)
        if (bio != null) body.put("bio", bio)
        if (phone != null) body.put("phone", phone)
        if (avatarColor != null) body.put("avatarColor", avatarColor)
        if (avatarUrl != null) body.put("avatarUrl", avatarUrl)
        val obj = put("/api/me", body)
        parseUser(obj.getJSONObject("user"))
    }

    suspend fun getChats(): List<ChatSummary> = withContext(Dispatchers.IO) {
        val arr = get("/api/chats").getJSONArray("chats")
        List(arr.length()) { i ->
            val item = arr.getJSONObject(i)
            val msgObj = item.optJSONObject("lastMessage")
            ChatSummary(
                peer = parseUser(item.getJSONObject("peer")),
                lastMessage = msgObj?.let { parseMessage(it) },
                unreadCount = item.optInt("unreadCount", 0)
            )
        }
    }

    suspend fun getUsers(query: String = ""): List<UserProfile> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val arr = get("/api/users?q=$encoded").getJSONArray("users")
        List(arr.length()) { i -> parseUser(arr.getJSONObject(i)) }
    }

    suspend fun getMessages(peerId: String): List<ChatMessage> = withContext(Dispatchers.IO) {
        val arr = get("/api/chats/$peerId/messages").getJSONArray("messages")
        List(arr.length()) { i -> parseMessage(arr.getJSONObject(i)) }
    }

    suspend fun getCalls(): List<CallRecord> = withContext(Dispatchers.IO) {
        val arr = get("/api/calls").getJSONArray("calls")
        List(arr.length()) { i ->
            val c = arr.getJSONObject(i)
            val peerObj = c.optJSONObject("peer")
            CallRecord(
                id = c.getString("id"),
                callType = c.getString("callType"),
                status = c.getString("status"),
                direction = c.getString("direction"),
                durationSec = c.optInt("durationSec", 0),
                startedAt = c.getString("startedAt"),
                peer = peerObj?.let { parseUser(it) }
            )
        }
    }


    suspend fun uploadMedia(fileName: String, bytes: ByteArray): Pair<String, String> = withContext(Dispatchers.IO) {
        val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        val body = JSONObject()
            .put("fileName", fileName)
            .put("base64", b64)
        val obj = post("/api/media", body)
        Pair(obj.getString("url"), obj.optString("type", "file"))
    }

    fun resolveMediaUrl(relativePath: String?): String? {
        if (relativePath.isNullOrEmpty()) return null
        if (relativePath.startsWith("http://") || relativePath.startsWith("https://")) return relativePath
        val sep = if (relativePath.contains("?")) "&" else "?"
        return "$baseUrl$relativePath${if (token.isNotEmpty()) "${sep}token=$token" else ""}"
    }

    private fun get(path: String): JSONObject {
        val req = Request.Builder()
            .url("$baseUrl$path")
            .apply { if (token.isNotEmpty()) header("Authorization", "Bearer $token") }
            .get()
            .build()
        return execute(req)
    }

    private fun post(path: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$baseUrl$path")
            .apply { if (token.isNotEmpty()) header("Authorization", "Bearer $token") }
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return execute(req)
    }

    private fun put(path: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$baseUrl$path")
            .apply { if (token.isNotEmpty()) header("Authorization", "Bearer $token") }
            .put(body.toString().toRequestBody(jsonType))
            .build()
        return execute(req)
    }

    private fun execute(request: Request): JSONObject {
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string()?.trim() ?: "{}"
            if (!raw.startsWith("{")) {
                throw IllegalStateException(
                    "Server JSON qaytarmadi (${res.code}). Server manzilini tekshiring (oxirida / bo‘lmasin): $baseUrl"
                )
            }
            val json = JSONObject(raw)
            if (!res.isSuccessful) {
                throw IllegalStateException(json.optString("error", "Server xatosi (${res.code})"))
            }
            return json
        }
    }

    companion object {
        fun parseUser(o: JSONObject) = UserProfile(
            id = o.getString("id"),
            email = o.optString("email", ""),
            username = o.optString("username", ""),
            phone = o.optString("phone", ""),
            displayName = o.getString("displayName"),
            bio = o.optString("bio", ""),
            avatarColor = o.optString("avatarColor", "#6366F1"),
            avatarUrl = o.optString("avatarUrl").takeIf { it.isNotEmpty() && it != "null" },
            online = o.optBoolean("online", false)
        )

        fun parseMessage(o: JSONObject) = ChatMessage(
            id = o.getString("id"),
            senderId = o.getString("senderId"),
            receiverId = o.getString("receiverId"),
            text = o.getString("text"),
            type = o.optString("type", "text"),
            mediaUrl = o.optString("mediaUrl").takeIf { it.isNotEmpty() && it != "null" },
            status = o.optString("status", "sent"),
            createdAt = o.getString("createdAt")
        )
    }
}
