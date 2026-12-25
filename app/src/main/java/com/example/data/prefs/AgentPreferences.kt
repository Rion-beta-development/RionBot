package com.example.data.prefs

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

data class AgentSettings(
    val confirmBeforeTouchActions: Boolean = true,
    val autoAttachScreenContext: Boolean = true,
    val maxAgentSteps: Int = 8,
    val hapticFeedbackEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK
)

/**
 * Encrypts user-entered custom provider API keys using Android Keystore AES/GCM.
 * Gracefully leaves values tagged so unit test environments without Keystore still function.
 */
class KeyCipher {
    private val alias = "rion_bot_provider_key"
    private val prefix = "enc:v1:"

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey) ?: run {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            gen.generateKey()
        }
    }.getOrNull()

    fun encrypt(plain: String): String {
        if (plain.isEmpty() || plain.startsWith(prefix)) return plain
        val key = getOrCreateKey() ?: return plain
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val bytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + bytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(bytes, 0, combined, iv.size, bytes.size)
            prefix + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault(plain)
    }

    fun decrypt(stored: String): String {
        if (!stored.startsWith(prefix)) return stored
        val key = getOrCreateKey() ?: return ""
        return runCatching {
            val combined = Base64.decode(stored.removePrefix(prefix), Base64.NO_WRAP)
            val iv = combined.copyOfRange(0, 12)
            val ciphertext = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrDefault("")
    }
}

class AgentPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "rion_bot_settings",
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AgentSettings> = _settings.asStateFlow()

    private fun readSettings(): AgentSettings {
        val rawTheme = prefs.getString(KEY_THEME, ThemeMode.DARK.name) ?: ThemeMode.DARK.name
        val theme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.DARK
        return AgentSettings(
            confirmBeforeTouchActions = prefs.getBoolean(KEY_CONFIRM_TOUCH, true),
            autoAttachScreenContext = prefs.getBoolean(KEY_AUTO_SCREEN, true),
            maxAgentSteps = prefs.getInt(KEY_MAX_STEPS, 8).coerceIn(1, 15),
            hapticFeedbackEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            themeMode = theme
        )
    }

    fun update(transform: (AgentSettings) -> AgentSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_CONFIRM_TOUCH, next.confirmBeforeTouchActions)
            .putBoolean(KEY_AUTO_SCREEN, next.autoAttachScreenContext)
            .putInt(KEY_MAX_STEPS, next.maxAgentSteps.coerceIn(1, 15))
            .putBoolean(KEY_HAPTICS, next.hapticFeedbackEnabled)
            .putString(KEY_THEME, next.themeMode.name)
            .apply()
        _settings.value = next
    }

    companion object {
        private const val KEY_CONFIRM_TOUCH = "confirm_before_touch"
        private const val KEY_AUTO_SCREEN = "auto_attach_screen"
        private const val KEY_MAX_STEPS = "max_agent_steps"
        private const val KEY_HAPTICS = "haptic_feedback"
        private const val KEY_THEME = "theme_mode"
    }
}
