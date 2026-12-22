package io.horizontalsystems.walletkit.core.managers

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import timber.log.Timber
import java.io.File

/**
 * Upgrade crash: Room expects `Transaction.programIds`, but the database left by the previous
 * release is already version 9 and does not have that column. The current kit adds `programIds`
 * only while migrating 8 → 9, then runs 9 → 10 and 10 → 11, which add `createdTokenAccount`,
 * `swapSrcMint` and `swapDstMint`. Schema validation then fails because `programIds` is still
 * missing. Add any column the pending migrations will not create, and leave `user_version`
 * unchanged so those migrations still run.
 */
internal object SolanaTransactionDbRepair {

    fun repair(context: Context) {
        val names = context.databaseList() ?: return
        for (name in names) {
            if (!isTransactionDatabase(name)) continue
            repairDatabase(context.getDatabasePath(name))
        }
    }

    private fun isTransactionDatabase(name: String): Boolean {
        return name.startsWith("Solana-") && name.endsWith("-txs")
    }

    private fun repairDatabase(file: File) {
        if (!file.exists()) return

        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
            if (!hasTransactionTable(db)) return

            val statements = SolanaTransactionSchema.alterStatements(db.version, transactionColumns(db))
            if (statements.isEmpty()) return

            db.beginTransaction()
            try {
                statements.forEach { db.execSQL(it) }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            Timber.i("Repaired Solana transaction database ${file.name}: ${statements.joinToString()}")
        } catch (e: Exception) {
            Timber.e(e, "Failed to repair Solana transaction database ${file.name}")
        } finally {
            db?.close()
        }
    }

    private fun hasTransactionTable(db: SQLiteDatabase): Boolean {
        db.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'Transaction' LIMIT 1",
            null
        ).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    private fun transactionColumns(db: SQLiteDatabase): Set<String> {
        val columns = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info(`Transaction`)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            if (nameIndex < 0) return emptySet()
            while (cursor.moveToNext()) {
                columns += cursor.getString(nameIndex)
            }
        }
        return columns
    }
}
