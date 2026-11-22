package io.horizontalsystems.walletkit.core.storage.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Upstream (current) 81→82: drop VIP / ProFeatures session keys.
 *
 * Note: safewallet3 used 81→82 for NodeInfo composite-PK rebuild.
 * That Safe4 change is applied here as [Migration_85_86] so both
 * lineages can upgrade without rewriting a already-shipped 81→82 step.
 */
object Migration_81_82 : Migration(81, 82) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `ProFeaturesSessionKey`")
    }
}
