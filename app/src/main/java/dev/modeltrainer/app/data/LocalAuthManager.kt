package dev.modeltrainer.app.data

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class AuthState(
    val isLoggedIn: Boolean = false,
    val email: String = "",
    val error: String = ""
)

class LocalAuthManager(context: Context) {
    private val prefs = context.getSharedPreferences("model_trainer_local_auth", Context.MODE_PRIVATE)

    fun currentState(): AuthState {
        val activeEmail = prefs.getString("active_email", "") ?: ""
        return AuthState(
            isLoggedIn = activeEmail.isNotBlank(),
            email = activeEmail
        )
    }

    fun register(emailRaw: String, password: String): Result<String> = runCatching {
        val email = emailRaw.trim().lowercase()
        require(email.contains("@") && email.contains(".")) { "Enter a valid email address." }
        require(password.length >= 6) { "Password must be at least 6 characters." }

        val users = loadUsers()
        if (users.has(email)) {
            error("Account already exists for $email. Switch to Sign In.")
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val hash = sha256(saltB64, password)
        users.put(email, JSONObject().put("salt", saltB64).put("hash", hash))
        prefs.edit()
            .putString("users_json", users.toString())
            .putString("active_email", email)
            .apply()
        email
    }

    fun login(emailRaw: String, password: String): Result<String> = runCatching {
        val email = emailRaw.trim().lowercase()
        require(email.contains("@")) { "Enter your registered email." }
        require(password.isNotEmpty()) { "Enter your password." }

        val users = loadUsers()
        if (!users.has(email)) error("No account found for $email. Tap Sign Up first.")
        val rec = users.getJSONObject(email)
        val expectedHash = rec.getString("hash")
        val actualHash = sha256(rec.getString("salt"), password)
        if (expectedHash != actualHash) error("Incorrect password.")

        prefs.edit().putString("active_email", email).apply()
        email
    }

    fun logout() {
        prefs.edit().remove("active_email").apply()
    }

    private fun loadUsers(): JSONObject {
        val raw = prefs.getString("users_json", "{}") ?: "{}"
        return runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
    }

    private fun sha256(salt: String, password: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("$salt:$password".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
