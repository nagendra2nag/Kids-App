package com.example.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.guardianDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "guardian_secure_prefs"
)

data class ParentSecurityConfig(
    val isRegistered: Boolean = false,
    val parentName: String = "",
    val biometricEnabled: Boolean = true,
    val isProtectionEnabled: Boolean = true,
    val lockSettingsApp: Boolean = true,
    val accessibilityDisclosureAccepted: Boolean = false,
    val failedPinAttempts: Int = 0,
    val pinLockoutUntilMs: Long = 0L,
    val recoveryQuestion: String = ""
)

sealed class PinVerificationResult {
    data object Success : PinVerificationResult()
    data class Failed(val attemptsRemaining: Int) : PinVerificationResult()
    data class LockedOut(val remainingSeconds: Long) : PinVerificationResult()
    data object NotConfigured : PinVerificationResult()
}

class SecureParentPrefs(
    private val dataStore: DataStore<Preferences>,
    private val crypto: CipherProvider
) {
    constructor(context: Context) : this(
        dataStore = context.applicationContext.guardianDataStore,
        crypto = KeystoreCrypto()
    )

    private object Keys {
        val IS_REGISTERED = booleanPreferencesKey("is_registered")
        val ENC_PARENT_NAME = stringPreferencesKey("enc_parent_name")
        val ENC_PIN_HASH = stringPreferencesKey("enc_pin_hash")
        val ENC_PIN_SALT = stringPreferencesKey("enc_pin_salt")
        val ENC_RECOVERY_QUESTION = stringPreferencesKey("enc_recovery_question")
        val ENC_RECOVERY_HASH = stringPreferencesKey("enc_recovery_hash")
        val ENC_RECOVERY_SALT = stringPreferencesKey("enc_recovery_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val PROTECTION_ENABLED = booleanPreferencesKey("protection_enabled")
        val LOCK_SETTINGS_APP = booleanPreferencesKey("lock_settings_app")
        val DISCLOSURE_ACCEPTED = booleanPreferencesKey("disclosure_accepted")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until")
    }

    val configFlow: Flow<ParentSecurityConfig> = dataStore.data.map { prefs ->
        ParentSecurityConfig(
            isRegistered = prefs[Keys.IS_REGISTERED] ?: false,
            parentName = prefs[Keys.ENC_PARENT_NAME]?.let { crypto.decrypt(it) }.orEmpty(),
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
            isProtectionEnabled = prefs[Keys.PROTECTION_ENABLED] ?: true,
            lockSettingsApp = prefs[Keys.LOCK_SETTINGS_APP] ?: true,
            accessibilityDisclosureAccepted = prefs[Keys.DISCLOSURE_ACCEPTED] ?: false,
            failedPinAttempts = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0,
            pinLockoutUntilMs = prefs[Keys.PIN_LOCKOUT_UNTIL] ?: 0L,
            recoveryQuestion = prefs[Keys.ENC_RECOVERY_QUESTION]?.let { crypto.decrypt(it) }.orEmpty()
        )
    }

    suspend fun getConfigSnapshot(): ParentSecurityConfig = configFlow.first()

    suspend fun registerParent(
        parentName: String,
        pin: String,
        biometricEnabled: Boolean,
        recoveryQuestion: String,
        recoveryAnswer: String
    ) {
        require(PinHasher.isValidPinFormat(pin)) { "PIN must be 4 to 8 digits" }
        val pinSalted = PinHasher.hashSecret(pin)
        val normalizedAnswer = recoveryAnswer.trim().lowercase()
        val recoverySalted = PinHasher.hashSecret(normalizedAnswer)

        dataStore.edit { prefs ->
            prefs[Keys.IS_REGISTERED] = true
            prefs[Keys.ENC_PARENT_NAME] = crypto.encrypt(parentName.trim())
            prefs[Keys.ENC_PIN_HASH] = crypto.encrypt(pinSalted.hashHex)
            prefs[Keys.ENC_PIN_SALT] = crypto.encrypt(pinSalted.saltHex)
            prefs[Keys.ENC_RECOVERY_QUESTION] = crypto.encrypt(recoveryQuestion.trim())
            prefs[Keys.ENC_RECOVERY_HASH] = crypto.encrypt(recoverySalted.hashHex)
            prefs[Keys.ENC_RECOVERY_SALT] = crypto.encrypt(recoverySalted.saltHex)
            prefs[Keys.BIOMETRIC_ENABLED] = biometricEnabled
            prefs[Keys.PROTECTION_ENABLED] = true
            prefs[Keys.LOCK_SETTINGS_APP] = true
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.PIN_LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun verifyPin(candidatePin: String, nowMs: Long = System.currentTimeMillis()): PinVerificationResult {
        val prefs = dataStore.data.first()
        if (prefs[Keys.IS_REGISTERED] != true) {
            return PinVerificationResult.NotConfigured
        }

        val lockoutUntil = prefs[Keys.PIN_LOCKOUT_UNTIL] ?: 0L
        if (lockoutUntil > nowMs) {
            val remainingSec = ((lockoutUntil - nowMs) + 999L) / 1000L
            return PinVerificationResult.LockedOut(remainingSec)
        }

        val expectedHash = prefs[Keys.ENC_PIN_HASH]?.let { crypto.decrypt(it) }.orEmpty()
        val expectedSalt = prefs[Keys.ENC_PIN_SALT]?.let { crypto.decrypt(it) }.orEmpty()
        if (expectedHash.isBlank() || expectedSalt.isBlank()) {
            return PinVerificationResult.NotConfigured
        }

        return if (PinHasher.verifySecret(candidatePin, expectedHash, expectedSalt)) {
            dataStore.edit { mutable ->
                mutable[Keys.FAILED_PIN_ATTEMPTS] = 0
                mutable[Keys.PIN_LOCKOUT_UNTIL] = 0L
            }
            PinVerificationResult.Success
        } else {
            val nextAttempts = (prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0) + 1
            val lockoutDurationMs = when {
                nextAttempts >= 10 -> 120_000L
                nextAttempts >= 5 -> 30_000L
                else -> 0L
            }
            dataStore.edit { mutable ->
                mutable[Keys.FAILED_PIN_ATTEMPTS] = nextAttempts
                mutable[Keys.PIN_LOCKOUT_UNTIL] = if (lockoutDurationMs > 0L) nowMs + lockoutDurationMs else 0L
            }
            if (lockoutDurationMs > 0L) {
                PinVerificationResult.LockedOut(lockoutDurationMs / 1000L)
            } else {
                val nextThreshold = if (nextAttempts < 5) 5 else 10
                PinVerificationResult.Failed(attemptsRemaining = (nextThreshold - nextAttempts).coerceAtLeast(1))
            }
        }
    }

    suspend fun verifyRecoveryAnswer(answer: String): Boolean {
        val prefs = dataStore.data.first()
        val hash = prefs[Keys.ENC_RECOVERY_HASH]?.let { crypto.decrypt(it) }.orEmpty()
        val salt = prefs[Keys.ENC_RECOVERY_SALT]?.let { crypto.decrypt(it) }.orEmpty()
        if (hash.isBlank() || salt.isBlank()) return false
        return PinHasher.verifySecret(answer.trim().lowercase(), hash, salt)
    }

    suspend fun updatePin(newPin: String) {
        require(PinHasher.isValidPinFormat(newPin)) { "PIN must be 4 to 8 digits" }
        val salted = PinHasher.hashSecret(newPin)
        dataStore.edit { prefs ->
            prefs[Keys.ENC_PIN_HASH] = crypto.encrypt(salted.hashHex)
            prefs[Keys.ENC_PIN_SALT] = crypto.encrypt(salted.saltHex)
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.PIN_LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.PROTECTION_ENABLED] = enabled }
    }

    suspend fun setLockSettingsApp(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.LOCK_SETTINGS_APP] = enabled }
    }

    suspend fun setAccessibilityDisclosureAccepted(accepted: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.DISCLOSURE_ACCEPTED] = accepted }
    }
}
