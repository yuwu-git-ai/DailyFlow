package com.example.data.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

class SecurityManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("daily_flow_security", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_LOCK_ENABLED = "lock_enabled"
        private const val KEY_LOCK_MODE = "lock_mode" // "APP" or "DIARY_ONLY"
        private const val KEY_PASSWORD_HASH = "password_hash"
        private const val KEY_SALT = "password_salt"
        private const val KEY_HINT = "password_hint"
        private const val KEY_PASSWORD_LENGTH = "password_length"
        private const val KEY_IS_NUMERIC = "password_is_numeric"
    }

    var isSessionUnlocked: Boolean = false

    fun isLockEnabled(): Boolean {
        return prefs.getBoolean(KEY_LOCK_ENABLED, false) &&
            prefs.getString(KEY_PASSWORD_HASH, null) != null
    }

    fun getLockMode(): String {
        return prefs.getString(KEY_LOCK_MODE, "APP") ?: "APP"
    }

    fun isDiaryOnlyLock(): Boolean {
        return isLockEnabled() && getLockMode() == "DIARY_ONLY"
    }

    fun isEntireAppLocked(): Boolean {
        return isLockEnabled() && getLockMode() == "APP"
    }

    fun getExpectedPasswordLength(): Int {
        return prefs.getInt(KEY_PASSWORD_LENGTH, 0)
    }

    fun isNumericPassword(): Boolean {
        return prefs.getBoolean(KEY_IS_NUMERIC, true)
    }

    fun setLockMode(mode: String) {
        val normalized = if (mode == "DIARY_ONLY") "DIARY_ONLY" else "APP"
        prefs.edit().putString(KEY_LOCK_MODE, normalized).apply()
    }

    fun verifyPassword(input: String): Boolean {
        if (input.isEmpty()) return false
        val storedHash = prefs.getString(KEY_PASSWORD_HASH, null) ?: return false
        val storedSalt = prefs.getString(KEY_SALT, null) ?: return false
        val computedHash = hashWithSalt(input, storedSalt)
        val valid = (storedHash == computedHash)
        if (valid) {
            isSessionUnlocked = true
            // Backfill length & numeric hint for passwords saved before v5
            if (prefs.getInt(KEY_PASSWORD_LENGTH, 0) == 0) {
                prefs.edit()
                    .putInt(KEY_PASSWORD_LENGTH, input.length)
                    .putBoolean(KEY_IS_NUMERIC, input.all { it.isDigit() })
                    .apply()
            }
        }
        return valid
    }

    fun setPassword(password: String, hint: String, mode: String = "APP") {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hash = hashWithSalt(password, salt)
        val normalizedMode = if (mode == "DIARY_ONLY") "DIARY_ONLY" else "APP"

        prefs.edit()
            .putBoolean(KEY_LOCK_ENABLED, true)
            .putString(KEY_PASSWORD_HASH, hash)
            .putString(KEY_SALT, salt)
            .putString(KEY_HINT, hint)
            .putString(KEY_LOCK_MODE, normalizedMode)
            .putInt(KEY_PASSWORD_LENGTH, password.length)
            .putBoolean(KEY_IS_NUMERIC, password.all { it.isDigit() })
            .apply()

        isSessionUnlocked = true
    }

    fun disableLock() {
        prefs.edit()
            .putBoolean(KEY_LOCK_ENABLED, false)
            .remove(KEY_PASSWORD_HASH)
            .remove(KEY_SALT)
            .remove(KEY_HINT)
            .remove(KEY_PASSWORD_LENGTH)
            .remove(KEY_IS_NUMERIC)
            .apply()
        isSessionUnlocked = false
    }

    fun getPasswordHint(): String {
        return prefs.getString(KEY_HINT, "") ?: ""
    }

    fun lockNow() {
        isSessionUnlocked = false
    }

    private fun hashWithSalt(password: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt.toByteArray(Charsets.UTF_8))
        val digest = md.digest(password.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }
}
