package io.horizontalsystems.walletkit.core.storage.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Combines:
 * 1) safewallet3 Migration_81_82 — NodeInfo PK → (id, type, chainType)
 * 2) Cleanup for safewallet3→current upgraders who never ran [Migration_81_82]
 *    (they already sit at DB v82 with NodeInfo done, but still have ProFeaturesSessionKey)
 *
 * Super/master node ids both start at 1 on-chain; id-only PK caused REPLACE overwrites.
 * NodeInfo is a local cache ([SuperNodeCacheManager] can re-fetch), so drop + recreate.
 */
object Migration_85_86 : Migration(85, 86) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // safewallet3 users at v82 skip Migration_81_82 (ProFeatures); drop here too.
        db.execSQL("DROP TABLE IF EXISTS `ProFeaturesSessionKey`")

        db.execSQL("DROP TABLE IF EXISTS `NodeInfo`")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `NodeInfo` (
                `id` INTEGER NOT NULL,
                `addr` TEXT NOT NULL,
                `creator` TEXT NOT NULL,
                `enode` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `isOfficial` INTEGER NOT NULL,
                `state` TEXT NOT NULL,
                `founders` TEXT NOT NULL,
                `incentivePlan` TEXT NOT NULL,
                `lastRewardHeight` INTEGER NOT NULL,
                `createHeight` INTEGER NOT NULL,
                `updateHeight` INTEGER NOT NULL,
                `name` TEXT NOT NULL,
                `isEdit` INTEGER NOT NULL,
                `totalVoteNum` TEXT NOT NULL,
                `totalAmount` TEXT NOT NULL,
                `allVoteNum` TEXT NOT NULL,
                `availableLimit` TEXT NOT NULL,
                `type` INTEGER NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `chainType` INTEGER NOT NULL,
                PRIMARY KEY(`id`, `type`, `chainType`)
            )
        """.trimIndent())
    }
}
