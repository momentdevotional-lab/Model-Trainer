package dev.modeltrainer.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveSyncState(
    val connected: Boolean = false,
    val driveOnlyMode: Boolean = true,
    val accessToken: String = "",
    val oauthClientId: String = "",
    val userEmail: String = "",
    val folderId: String = "",
    val lastSyncLabel: String = "Not connected",
    val isSyncing: Boolean = false
)

class GoogleDriveSync {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun verifyAndEnsureFolder(token: String): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(token.isNotBlank()) { "Google Drive OAuth token is empty." }

            // 1. Verify token & fetch user email
            val aboutReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            val email = http.newCall(aboutReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Drive auth failed (HTTP ${resp.code}): ${body.take(180)}")
                JSONObject(body).optJSONObject("user")?.optString("emailAddress").orEmpty()
                    .ifBlank { "Google Account" }
            }

            // 2. Find or create ModelTrainer folder
            val query = URLEncoder.encode(
                "name = 'ModelTrainer' and mimeType = 'application/vnd.google-apps.folder' and trashed = false",
                "UTF-8"
            )
            val findReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name)&pageSize=1")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            val existingId = http.newCall(findReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Drive search failed (HTTP ${resp.code})")
                val files = JSONObject(body).optJSONArray("files") ?: JSONArray()
                if (files.length() > 0) files.getJSONObject(0).optString("id") else ""
            }

            val folderId = existingId.ifBlank {
                val meta = JSONObject()
                    .put("name", "ModelTrainer")
                    .put("mimeType", "application/vnd.google-apps.folder")
                val createReq = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files?fields=id")
                    .addHeader("Authorization", "Bearer $token")
                    .post(meta.toString().toRequestBody(jsonType))
                    .build()
                http.newCall(createReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("Folder create failed (HTTP ${resp.code})")
                    JSONObject(body).optString("id")
                }
            }

            email to folderId
        }
    }

    suspend fun uploadJsonFile(
        token: String,
        folderId: String,
        fileName: String,
        jsonContent: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val query = URLEncoder.encode(
                "name = '$fileName' and '$folderId' in parents and trashed = false",
                "UTF-8"
            )
            val findReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id)&pageSize=1")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            val existingId = http.newCall(findReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files") ?: JSONArray()
                if (files.length() > 0) files.getJSONObject(0).optString("id") else ""
            }

            val metadata = JSONObject().put("name", fileName)
            if (existingId.isBlank()) {
                metadata.put("parents", JSONArray().put(folderId))
            }

            val multipart = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadata.toString().toRequestBody(jsonType))
                .addPart(jsonContent.toRequestBody(jsonType))
                .build()

            val url = if (existingId.isBlank()) {
                "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
            } else {
                "https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=multipart&fields=id"
            }

            val reqBuilder = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")

            val req = if (existingId.isBlank()) reqBuilder.post(multipart).build()
            else reqBuilder.patch(multipart).build()

            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Upload failed (HTTP ${resp.code}): ${body.take(160)}")
                JSONObject(body).optString("id")
            }
        }
    }

    fun buildOAuthUrl(clientId: String): String {
        val scope = URLEncoder.encode("https://www.googleapis.com/auth/drive.file openid email", "UTF-8")
        val redirect = URLEncoder.encode("https://developers.google.com/oauthplayground", "UTF-8")
        return if (clientId.isNotBlank()) {
            "https://accounts.google.com/o/oauth2/v2/auth?client_id=${URLEncoder.encode(clientId.trim(), "UTF-8")}&redirect_uri=$redirect&response_type=token&scope=$scope"
        } else {
            "https://developers.google.com/oauthplayground"
        }
    }
}
