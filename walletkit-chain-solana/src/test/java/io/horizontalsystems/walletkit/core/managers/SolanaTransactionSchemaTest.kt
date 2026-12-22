package io.horizontalsystems.walletkit.core.managers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SolanaTransactionSchemaTest {

    private val legacyColumns = setOf(
        "hash",
        "timestamp",
        "fee",
        "from",
        "to",
        "amount",
        "error",
        "pending",
        "blockHash",
        "lastValidBlockHeight",
        "base64Encoded",
        "retryCount",
    )

    @Test
    fun version8LeavesProgramIdsForTheKitMigration() {
        assertTrue(SolanaTransactionSchema.alterStatements(8, legacyColumns).isEmpty())
    }

    @Test
    fun version9WithoutProgramIdsAddsOnlyThatColumn() {
        assertEquals(
            listOf("ALTER TABLE `Transaction` ADD COLUMN `programIds` TEXT"),
            SolanaTransactionSchema.alterStatements(9, legacyColumns),
        )
    }

    @Test
    fun version9WithProgramIdsNeedsNoRepair() {
        assertTrue(
            SolanaTransactionSchema.alterStatements(9, legacyColumns + "programIds").isEmpty()
        )
    }

    @Test
    fun upgradedTableMissingOnlyProgramIdsAddsThatColumn() {
        val foundAfterFailedUpgrade = legacyColumns + setOf(
            "createdTokenAccount",
            "swapSrcMint",
            "swapDstMint",
        )
        assertEquals(
            listOf("ALTER TABLE `Transaction` ADD COLUMN `programIds` TEXT"),
            SolanaTransactionSchema.alterStatements(11, foundAfterFailedUpgrade),
        )
    }

    @Test
    fun currentSchemaNeedsNoRepair() {
        val columns = legacyColumns + setOf(
            "programIds",
            "createdTokenAccount",
            "swapSrcMint",
            "swapDstMint",
        )
        assertTrue(SolanaTransactionSchema.alterStatements(11, columns).isEmpty())
    }
}
