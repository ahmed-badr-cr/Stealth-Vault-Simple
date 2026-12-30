package com.stealth.vaultnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VaultTransferProgressTest {

    @Test
    fun progressComputedProperties_handleZeroSingleMultipleAndClamping() {
        val zero = VaultTransferProgress(
            transferId = "t-zero",
            vaultMode = VaultMode.PRIMARY,
            operation = "EXPORT",
            total = 0,
            processed = 0
        )
        assertEquals(0f, zero.fraction, 0.0001f)
        assertEquals(0, zero.percent)
        assertEquals(0, zero.currentItemNumber)

        val singleStart = VaultTransferProgress(
            transferId = "t-one",
            vaultMode = VaultMode.PRIMARY,
            operation = "EXPORT",
            total = 1,
            processed = 0
        )
        assertEquals(0f, singleStart.fraction, 0.0001f)
        assertEquals(0, singleStart.percent)
        assertEquals(1, singleStart.currentItemNumber)

        val singleDone = singleStart.copy(processed = 1, completed = 1)
        assertEquals(1f, singleDone.fraction, 0.0001f)
        assertEquals(100, singleDone.percent)
        assertEquals(1, singleDone.currentItemNumber)

        val multiStart = VaultTransferProgress(
            transferId = "t-multi",
            vaultMode = VaultMode.DECOY,
            operation = "IMPORT",
            total = 5,
            processed = 0
        )
        assertEquals(0f, multiStart.fraction, 0.0001f)
        assertEquals(0, multiStart.percent)
        assertEquals(1, multiStart.currentItemNumber)

        val multiMid = multiStart.copy(processed = 2, completed = 2)
        assertEquals(0.4f, multiMid.fraction, 0.0001f)
        assertEquals(40, multiMid.percent)
        assertEquals(3, multiMid.currentItemNumber)

        val multiDone = multiStart.copy(processed = 5, completed = 4, failed = 1)
        assertEquals(1f, multiDone.fraction, 0.0001f)
        assertEquals(100, multiDone.percent)
        assertEquals(5, multiDone.currentItemNumber)

        val overMax = multiStart.copy(processed = 9, completed = 5)
        assertEquals(1f, overMax.fraction, 0.0001f)
        assertEquals(100, overMax.percent)
        assertEquals(5, overMax.currentItemNumber)

        val belowZero = multiStart.copy(processed = -3, completed = 0)
        assertEquals(0f, belowZero.fraction, 0.0001f)
        assertEquals(0, belowZero.percent)
        assertEquals(1, belowZero.currentItemNumber)
    }

    @Test
    fun visibleForMode_enforcesPrimaryAndDecoyIsolation() {
        val primary = VaultTransferProgress(
            transferId = "p-1",
            vaultMode = VaultMode.PRIMARY,
            operation = "EXPORT",
            total = 3,
            processed = 1,
            completed = 1
        )
        val decoy = primary.copy(transferId = "d-1", vaultMode = VaultMode.DECOY)
        val missing: VaultTransferProgress? = null

        assertEquals(primary, primary.visibleForMode(VaultMode.PRIMARY))
        assertNull(primary.visibleForMode(VaultMode.DECOY))
        assertEquals(decoy, decoy.visibleForMode(VaultMode.DECOY))
        assertNull(decoy.visibleForMode(VaultMode.PRIMARY))
        assertNull(missing.visibleForMode(VaultMode.PRIMARY))
        assertNull(missing.visibleForMode(VaultMode.DECOY))
    }

    @Test
    fun transferManagerProgressLifecycle_updatesAndClearsOnlyMatchingId() {
        val primary = VaultTransferProgress(
            transferId = "life-primary",
            vaultMode = VaultMode.PRIMARY,
            operation = "EXPORT",
            total = 4,
            processed = 1,
            completed = 1
        )
        val decoy = VaultTransferProgress(
            transferId = "life-decoy",
            vaultMode = VaultMode.DECOY,
            operation = "EXPORT",
            total = 2,
            processed = 1,
            completed = 1
        )
        try {
            VaultTransferManager.updateProgress(primary)
            assertEquals(primary, VaultTransferManager.progressFlow.value)

            // A stale clear call for a different transfer ID must not wipe the active transfer.
            VaultTransferManager.clearProgress("stale-id")
            assertEquals(primary, VaultTransferManager.progressFlow.value)

            VaultTransferManager.clearProgress("life-primary")
            assertNull(VaultTransferManager.progressFlow.value)

            VaultTransferManager.updateProgress(decoy)
            assertEquals(decoy, VaultTransferManager.progressFlow.value)

            VaultTransferManager.clearProgress("life-primary")
            assertEquals(decoy, VaultTransferManager.progressFlow.value)

            VaultTransferManager.clearProgress("life-decoy")
            assertNull(VaultTransferManager.progressFlow.value)
        } finally {
            VaultTransferManager.clearProgress("life-primary")
            VaultTransferManager.clearProgress("life-decoy")
        }
    }
}
