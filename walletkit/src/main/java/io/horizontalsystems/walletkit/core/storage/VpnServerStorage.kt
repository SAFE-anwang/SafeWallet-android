package io.horizontalsystems.walletkit.core.storage

import io.horizontalsystems.walletkit.entities.VpnServerInfo

class VpnServerStorage(appDatabase: AppDatabase) {

    private val dao: VpnServerInfoDao by lazy {
        appDatabase.vpnServerDao()
    }

    fun allVpnServer(): List<VpnServerInfo> {
        return dao.getAll()
    }

    fun save(vpnInfo: VpnServerInfo) {
        dao.insert(vpnInfo)
    }

    fun update(vpnInfo: VpnServerInfo) {
        dao.update(vpnInfo)
    }

    fun clearAll() {
        dao.clear()
    }
}
