package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirestoreSyncHelper
import com.example.data.RtdbSyncHelper
import com.example.data.WaterPlantRepository
import com.example.model.*
import com.example.util.SparkStorageOptimizer
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SparkStorageOptimizerTest {

    private lateinit var context: Context
    private lateinit var repository: WaterPlantRepository

    @Before
    fun setUp() {
        WaterPlantRepository.resetInstanceForTesting()
        val app = ApplicationProvider.getApplicationContext<Application>()
        context = app
        repository = WaterPlantRepository.getInstance(context)
        repository.switchUserRole(UserRole.ADMIN)
    }

    @Test
    fun testGzipCloudBackupCompressionIsBitForBitLosslessAndSavesSpace() {
        // Build realistic multi-record JSON payload (simulating RO plant business data)
        val sb = StringBuilder("{\"customers\":[")
        for (i in 1..60) {
            if (i > 1) sb.append(',')
            sb.append("{\"id\":\"cust_$i\",\"name\":\"Al-Rehman Traders $i\",\"phone\":\"0300123456$i\",\"area\":\"Block A Gulshan\",\"balance\":${i * 150}.0,\"urdu\":\"آبِ باراں پلانٹ\"}")
        }
        sb.append("]}")
        val originalJson = sb.toString()

        val compressed = SparkStorageOptimizer.compressJsonToGzipBase64(originalJson)
        assertTrue(
            "GZIP+Base64 should shrink JSON dramatically (was ${originalJson.length}, now ${compressed.length})",
            compressed.length < (originalJson.length * 0.45)
        )

        val restored = SparkStorageOptimizer.decompressGzipBase64(compressed)
        assertEquals("Decompressed JSON MUST match original bit-for-bit (including Urdu UTF-8)", originalJson, restored)
    }

    @Test
    fun testLeanRtdbPayloadStripsDeadWeightWithoutAlteringModelDefaults() {
        // Critical safety check: UserAccount with explicitly EMPTY otherUserDataActions must NOT revert to default ALL_ACTIONS!
        val restrictedUser = UserAccount(
            id = "staff_lean_01",
            name = "Restricted User",
            username = "ruser",
            role = UserRole.INCHARGE,
            permissions = mapOf(AppModule.DELIVERIES.name to listOf(PermissionAction.VIEW.name)),
            otherUserDataActions = emptyList(),
            restrictToOwnDataOnly = true,
            hasExplicitPermissions = true,
            active = true
        )

        val userPayload = RtdbSyncHelper.toRtdbPayload(
            data = restrictedUser,
            ownerId = "owner_123",
            memberUids = listOf("u1", "u2", "u3"),
            memberEmails = listOf("a@example.com", "b@example.com"),
            plantId = PermissionDefaults.DEFAULT_PLANT_ID,
            useServerTimestamp = false
        )
        assertFalse("Lean payload must NOT duplicate memberUids", userPayload.containsKey("memberUids"))
        assertFalse("Lean payload must NOT duplicate memberEmails", userPayload.containsKey("memberEmails"))

        val deserializedUser = FirestoreSyncHelper.fromFirestoreMap(userPayload, restrictedUser.id, UserAccount::class.java)
        assertNotNull(deserializedUser)
        assertEquals(restrictedUser.id, deserializedUser!!.id)
        assertEquals(restrictedUser.name, deserializedUser.name)
        assertEquals(emptyList<String>(), deserializedUser.otherUserDataActions)
        assertTrue(deserializedUser.restrictToOwnDataOnly)

        // Delivery with blank optional fields & empty viewedBy must round-trip identically
        val delivery = Delivery(
            id = "del_lean_01",
            deliveryNumber = "DEL-1001",
            customerId = "cust_1",
            customerName = "Ali Store",
            date = "2026-12-10",
            totalAmount = 1500.0,
            paymentCollected = 1500.0,
            notes = "",
            viewedBy = emptyList()
        )
        val delPayload = RtdbSyncHelper.toRtdbPayload(
            data = delivery,
            ownerId = "owner_123",
            plantId = PermissionDefaults.DEFAULT_PLANT_ID,
            useServerTimestamp = false
        )
        assertFalse("Blank optional notes should be omitted to save space", delPayload.containsKey("notes"))
        assertFalse("Empty viewedBy list should be omitted to save space", delPayload.containsKey("viewedBy"))
        assertFalse(delPayload.containsKey("memberUids"))

        val deserializedDel = FirestoreSyncHelper.fromFirestoreMap(delPayload, delivery.id, Delivery::class.java)
        assertNotNull(deserializedDel)
        assertEquals(delivery.deliveryNumber, deserializedDel!!.deliveryNumber)
        assertEquals(delivery.totalAmount, deserializedDel.totalAmount, 0.001)
        assertEquals("", deserializedDel.notes)
        assertTrue(deserializedDel.viewedBy.isEmpty())
    }

    @Test
    fun testSmartRollingCloudBackupRetentionNeverDeletesLatestManualOrAutoSnapshots() {
        // 6 backups (<= 7) -> prune NOTHING
        val sixBackups = (1..6).map { "b_$it" to (it * 1000L) }
        assertTrue(SparkStorageOptimizer.selectCloudBackupIdsToPrune(sixBackups).isEmpty())

        // 10 backups: 4 MANUAL (timestamps 100..400) + 6 AUTOMATIC (timestamps 500..1000)
        // Should keep 3 newest MANUAL (m4, m3, m2) + 4 newest AUTOMATIC (a6, a5, a4, a3) = 7 total
        // Should prune ONLY m1, a1, a2 (3 oldest surplus snapshots)
        val backups = listOf(
            "m1" to 100L, "m2" to 200L, "m3" to 300L, "m4" to 400L,
            "a1" to 500L, "a2" to 600L, "a3" to 700L, "a4" to 800L, "a5" to 900L, "a6" to 1000L
        )
        val types = mapOf(
            "m1" to "MANUAL", "m2" to "MANUAL", "m3" to "MANUAL", "m4" to "MANUAL",
            "a1" to "AUTOMATIC", "a2" to "AUTOMATIC", "a3" to "AUTOMATIC",
            "a4" to "AUTOMATIC", "a5" to "AUTOMATIC", "a6" to "AUTOMATIC"
        )
        val toPrune = SparkStorageOptimizer.selectCloudBackupIdsToPrune(backups, types)
        assertEquals(setOf("m1", "a1", "a2"), toPrune.toSet())
    }

    @Test
    fun testRecentAlertsPruningAndLiveHealthReport() {
        val alerts = (1..35).map { "alert_$it" to (it * 1000L) }
        val toDrop = SparkStorageOptimizer.selectRecentAlertKeysToPrune(alerts, maxKeep = 25)
        assertEquals(10, toDrop.size)
        assertTrue(toDrop.contains("alert_1"))
        assertFalse(toDrop.contains("alert_35"))

        val health = repository.computeSparkStorageHealthReport()
        assertTrue("Fresh plant should be well under 50% of 1 GB Spark limit", health.isHealthy)
        assertTrue("Estimated years remaining should be positive", health.estimatedYearsRemaining >= 10.0)
        assertEquals(6, health.categories.size)
    }
}
