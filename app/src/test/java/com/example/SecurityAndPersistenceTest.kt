package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.apps.InstalledAppsRepository
import com.example.data.local.AccessEventType
import com.example.data.local.GuardianDatabase
import com.example.data.local.ManagedAppEntity
import com.example.data.repository.GuardianRepository
import com.example.domain.AccessDecision
import com.example.security.CipherProvider
import com.example.security.PinHasher
import com.example.security.PinVerificationResult
import com.example.security.SecureParentPrefs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndPersistenceTest {

    private lateinit var context: Context
    private lateinit var db: GuardianDatabase
    private lateinit var prefsFile: File
    private lateinit var prefs: SecureParentPrefs
    private lateinit var repo: GuardianRepository

    private class TestCipherProvider : CipherProvider {
        override fun encrypt(plaintext: String): String =
            "enc:" + Base64.getEncoder().encodeToString(plaintext.toByteArray())

        override fun decrypt(ciphertext: String): String? {
            if (!ciphertext.startsWith("enc:")) return null
            return String(Base64.getDecoder().decode(ciphertext.removePrefix("enc:")))
        }
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsFile = File(context.filesDir, "test_prefs_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(produceFile = { prefsFile })
        prefs = SecureParentPrefs(dataStore, TestCipherProvider())
        repo = GuardianRepository(
            context = context,
            dao = db.guardianDao(),
            prefs = prefs,
            appsRepo = InstalledAppsRepository(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    @Test
    fun `PBKDF2 pin hashing verifies correct pin and rejects wrong pin`() {
        val salted = PinHasher.hashSecret("4829")
        assertTrue(PinHasher.verifySecret("4829", salted.hashHex, salted.saltHex))
        assertFalse(PinHasher.verifySecret("1234", salted.hashHex, salted.saltHex))
    }

    @Test
    fun `parent registration, pin lockout after 5 failures, and recovery answer reset work`() = runTest {
        prefs.registerParent(
            parentName = "Morgan",
            pin = "7391",
            biometricEnabled = true,
            recoveryQuestion = "First pet?",
            recoveryAnswer = "Biscuit"
        )

        assertTrue(prefs.verifyPin("7391", nowMs = 1_000L) is PinVerificationResult.Success)

        repeat(4) {
            val fail = prefs.verifyPin("0000", nowMs = 2_000L + it)
            assertTrue(fail is PinVerificationResult.Failed)
        }
        val fifthFail = prefs.verifyPin("0000", nowMs = 10_000L)
        assertTrue(fifthFail is PinVerificationResult.LockedOut)

        // Even correct PIN is rejected during cooldown lockout
        val duringLockout = prefs.verifyPin("7391", nowMs = 15_000L)
        assertTrue(duringLockout is PinVerificationResult.LockedOut)

        // After 30s cooldown, correct PIN succeeds
        val afterLockout = prefs.verifyPin("7391", nowMs = 45_000L)
        assertTrue(afterLockout is PinVerificationResult.Success)

        // Recovery answer verification (case-insensitive)
        assertTrue(prefs.verifyRecoveryAnswer("  biscuit "))
        assertFalse(prefs.verifyRecoveryAnswer("wrong"))
    }

    @Test
    fun `temporary access grant expires automatically and logs TEMP_GRANT_EXPIRED`() = runTest {
        repo.registerParent("Morgan", "5566", true, "Pet?", "Max")
        db.guardianDao().upsertManagedApp(
            ManagedAppEntity(
                packageName = "com.example.game",
                appName = "Sample Game",
                isRestricted = true,
                tempUnlockUntilMs = 10_000L
            )
        )

        val expired = repo.expireTempUnlocksIfNeeded(nowMs = 20_000L)
        assertEquals(1, expired.size)

        val updatedApp = db.guardianDao().getManagedApp("com.example.game")!!
        assertEquals(0L, updatedApp.tempUnlockUntilMs)

        val decision = repo.evaluateForegroundPackage("com.example.game")
        assertTrue(decision is AccessDecision.Blocked)

        val events = db.guardianDao().observeAccessEvents(50).first()
        assertTrue(events.any { it.eventType == AccessEventType.TEMP_GRANT_EXPIRED })
    }
}
