package com.jestk.browser.sync

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.core.crypto.NavAiCrypto
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import javax.crypto.AEADBadTagException

class CoreCryptoAndSyncTest {

    @Test
    fun aesGcm_roundTripUsesUniqueIvsAndRejectsTamperingOrWrongKey() {
        val salt = NavAiCrypto.generateSalt()
        val key = NavAiCrypto.deriveKey("correct horse battery staple".toCharArray(), salt, iterations = 10_000)
        val otherKey = NavAiCrypto.deriveKey("wrong passphrase".toCharArray(), salt, iterations = 10_000)

        val e1 = NavAiCrypto.encryptString("""{"url":"https://example.com"}""", key, salt, aad = "bookmarks")
        val e2 = NavAiCrypto.encryptString("""{"url":"https://example.com"}""", key, salt, aad = "bookmarks")

        assertThat(e1).isNotEqualTo(e2)
        assertThat(NavAiCrypto.decryptString(e1, key, aad = "bookmarks"))
            .isEqualTo("""{"url":"https://example.com"}""")

        assertThrows(AEADBadTagException::class.java) {
            NavAiCrypto.decryptString(e1, otherKey, aad = "bookmarks")
        }
        assertThrows(AEADBadTagException::class.java) {
            NavAiCrypto.decryptString(e1, key, aad = "history")
        }
        val tampered = e1.dropLast(2) + if (e1.endsWith("AA")) "BB" else "AA"
        assertThrows(Exception::class.java) {
            NavAiCrypto.decryptString(tampered, key, aad = "bookmarks")
        }
    }

    @Test
    fun recoveryKey_isFormattedInEightGroupsOfFourUnambiguousChars() {
        val r1 = NavAiCrypto.generateRecoveryKey()
        val r2 = NavAiCrypto.generateRecoveryKey()
        assertThat(r1).matches("^[A-Z2-9]{4}(-[A-Z2-9]{4}){7}$")
        assertThat(r1).isNotEqualTo(r2)
    }

    @Test
    fun conflictResolver_handlesTombstonesAndDeterministicDeviceTieBreak() {
        val local = listOf(
            SyncRecord("b1", SyncDataType.BOOKMARKS, "enc-old", updatedAt = 100, deviceId = "phone"),
            SyncRecord("b2", SyncDataType.BOOKMARKS, "enc-del", updatedAt = 100, deletedAt = 300, deviceId = "phone"),
            SyncRecord("b3", SyncDataType.BOOKMARKS, "enc-tie-a", updatedAt = 200, deviceId = "a-dev"),
            SyncRecord("b4", SyncDataType.BOOKMARKS, "enc-only-local", updatedAt = 50, deviceId = "phone"),
        )
        val remote = listOf(
            SyncRecord("b1", SyncDataType.BOOKMARKS, "enc-new", updatedAt = 250, deviceId = "win"),
            SyncRecord("b2", SyncDataType.BOOKMARKS, "enc-live", updatedAt = 200, deviceId = "win"),
            SyncRecord("b3", SyncDataType.BOOKMARKS, "enc-tie-z", updatedAt = 200, deviceId = "z-dev"),
            SyncRecord("b5", SyncDataType.BOOKMARKS, "enc-only-remote", updatedAt = 60, deviceId = "win"),
        )

        val result = SyncConflictResolver.merge(local, remote)
        val byId = result.merged.associateBy { it.id }

        assertThat(byId["b1"]!!.encryptedPayload).isEqualTo("enc-new")
        assertThat(byId["b2"]!!.isDeleted).isTrue()
        assertThat(byId["b3"]!!.deviceId).isEqualTo("z-dev")
        assertThat(result.toUpload.map { it.id }).containsExactly("b2", "b4")
        assertThat(result.toApplyLocally.map { it.id }).containsExactly("b1", "b3", "b5")
        assertThat(result.conflictsResolved).isEqualTo(3)
    }

    @Test
    fun qrPairing_roundTripsHttpsAndRejectsHttp() {
        val payload = DevicePairingPayload(
            backend = SyncBackendType.CLOUDFLARE_FREE,
            endpointUrl = "https://sync.example.workers.dev/v1",
            pairingTokenHash = "sha256-abc123",
            expiresAtEpochMs = 999_999L,
        )
        val uri = payload.toQrUri()
        val parsed = DevicePairingPayload.parseQrUri(uri).getOrThrow()
        assertThat(parsed).isEqualTo(payload)
        assertThat(parsed.isExpired(100L)).isFalse()
        assertThat(parsed.isExpired(1_000_000L)).isTrue()

        val httpPayload = payload.copy(endpointUrl = "http://insecure.example.com")
        assertThrows(IllegalArgumentException::class.java) { httpPayload.toQrUri() }
        assertThat(DevicePairingPayload.parseQrUri("navai-sync://pair?backend=webdav&endpoint=http://x&hash=a&exp=1").isFailure)
            .isTrue()
    }

    @Test
    fun coreCryptoAndSync_containZeroAndroidImportsForWindowsReuse() {
        val files = listOf(
            File("src/main/kotlin/com/jestk/browser/core/crypto/NavAiCrypto.kt"),
            File("src/main/kotlin/com/jestk/browser/sync/SyncModelsAndConflict.kt"),
        )
        for (file in files) {
            assertThat(file.exists()).isTrue()
            assertThat(file.readText()).doesNotContain("import android.")
        }
    }
}
