package io.horizontalsystems.walletkit.core.storage

import androidx.room.*
import io.horizontalsystems.walletkit.entities.ActiveAccount
import io.horizontalsystems.walletkit.entities.VpnServerInfo
import io.reactivex.Flowable

@Dao
interface VpnServerInfoDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(vpnServerInfo: VpnServerInfo)

    @Update
    fun update(vpnServerInfo: VpnServerInfo)

    @Query("SELECT * FROM VpnServerInfo")
    fun getAll(): List<VpnServerInfo>

    @Query("DELETE FROM VpnServerInfo")
    fun clear()
}
