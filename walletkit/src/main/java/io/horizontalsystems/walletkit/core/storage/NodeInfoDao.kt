package io.horizontalsystems.walletkit.core.storage

import androidx.room.*
import io.horizontalsystems.walletkit.modules.safe4.node.NodeInfo

@Dao
interface NodeInfoDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(token: NodeInfo)


    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(tokens: List<NodeInfo>)

    @Update
    fun update(tokens: List<NodeInfo>)

    @Update
    fun update(token: NodeInfo)

    @Query("DELETE FROM NodeInfo WHERE id = :id AND type = :type AND chainType = :chainType")
    fun delete(id: Long, type: Int, chainType: Int)



    @Query("DELETE FROM NodeInfo WHERE type=:type AND chainType = :chainType")
    fun deleteNodeInfoList(type: Int, chainType: Int)


    @Query("SELECT * FROM NodeInfo WHERE type=:type AND chainType = :chainType ORDER BY sortOrder ASC")
    fun getNodeInfoList(type: Int, chainType: Int): List<NodeInfo>

}
