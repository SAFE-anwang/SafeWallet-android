package io.horizontalsystems.walletkit.core.managers

/**
 * Columns added by solana-kit-android after the previous release database stopped at version 9
 * without `programIds`. A migration only runs when the stored version is below the version that
 * introduced the column, so a database already at or past that version needs the column added
 * before Room opens it.
 */
internal object SolanaTransactionSchema {
    private const val PROGRAM_IDS_VERSION = 9
    private const val CREATED_TOKEN_ACCOUNT_VERSION = 10
    private const val SWAP_MINTS_VERSION = 11

    fun alterStatements(userVersion: Int, columns: Set<String>): List<String> {
        if (userVersion <= 0) return emptyList()

        val statements = mutableListOf<String>()
        if (userVersion >= PROGRAM_IDS_VERSION && "programIds" !in columns) {
            statements += "ALTER TABLE `Transaction` ADD COLUMN `programIds` TEXT"
        }
        if (userVersion >= CREATED_TOKEN_ACCOUNT_VERSION && "createdTokenAccount" !in columns) {
            statements += "ALTER TABLE `Transaction` ADD COLUMN `createdTokenAccount` INTEGER"
        }
        if (userVersion >= SWAP_MINTS_VERSION) {
            if ("swapSrcMint" !in columns) {
                statements += "ALTER TABLE `Transaction` ADD COLUMN `swapSrcMint` TEXT"
            }
            if ("swapDstMint" !in columns) {
                statements += "ALTER TABLE `Transaction` ADD COLUMN `swapDstMint` TEXT"
            }
        }
        return statements
    }
}
