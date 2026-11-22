package io.horizontalsystems.walletkit.core.storage

import androidx.room.*
import io.horizontalsystems.walletkit.modules.safe4.node.proposal.ProposalState

@Dao
interface ProposalStateDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(proposalState: ProposalState)

    @Update
    fun update(proposalState: ProposalState)

    //"SELECT `value` FROM SyncerState WHERE `key` = :key"
    @Query("SELECT * FROM ProposalState WHERE `address` = :address AND `proposalId` = :proposalId AND `chainType` = :chainType")
    fun get(address: String, proposalId: Int, chainType: Int): ProposalState?

}
