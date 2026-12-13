package io.horizontalsystems.bankwallet.modules.safe4.node

import android.util.Log
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.storage.LockRecordDao
import io.horizontalsystems.walletkit.modules.safe4.node.LockRecordInfo

class LockRecordInfoRepository(
    private val lockRecordDao: LockRecordDao
) {

    fun getRecordsPaged(creator: String, currentHeight: Long, limit: Int, offset: Int): List<LockRecordInfo> {
        Log.d("LockedInfoViewModel", "currentHeight=$currentHeight")
        val chainType = getChainType()
        return lockRecordDao.getRecordsPaged(norm(creator), chainType, limit, offset)
    }

    fun getVoteRecordsPaged(creator: String, limit: Int, offset: Int): List<LockRecordInfo> {
        val chainType = getChainType()
        return lockRecordDao.getVoteRecordsPaged(norm(creator), chainType, limit, offset)
    }

    fun getEnableReleaseVotedRecordsPaged(creator: String, currentHeight: Long, limit: Int, offset: Int): List<LockRecordInfo> {
        val chainType = getChainType()
        // currentHeight 仅供调用方兼容；列表口径与 safewallet3 一致，不按高度过滤
        return lockRecordDao.getVotedRecordsPaged(norm(creator), chainType, limit, offset)
    }

    fun queryNeedUpdateRecords(creator: String): List<LockRecordInfo> {
        val chainType = getChainType()
        return lockRecordDao.queryNeedUpdateRecords(norm(creator), chainType)
    }

    fun getRecordsForEnableWithdraw(creator: String, currentHeight: Long): List<LockRecordInfo>? {
        Log.d("LockedInfoViewModel", "currentHeight=$currentHeight")
        val chainType = getChainType()
        return lockRecordDao.getRecordsForEnableWithdraw(norm(creator), chainType, currentHeight)
    }

    fun getEnableWithdrawIds(creator: String, currentHeight: Long, type: Int): List<Long>? {
        Log.d("LockedInfoViewModel", "currentHeight=$currentHeight")
        val chainType = getChainType()
        return lockRecordDao.getEnableWithdrawIds(norm(creator), chainType, currentHeight, type)
    }

    fun getTotal(creator: String): Int {
        val chainType = getChainType()
        return lockRecordDao.getLockRecordTotal(norm(creator), chainType)
    }

    fun getEnableReleaseVoteTotal(creator: String, currentHeight: Long): Int {
        val chainType = getChainType()
        // 列表总数：所有已投票待释放（releaseHeight != 0）
        return lockRecordDao.getEnableReleaseVoteTotal(norm(creator), chainType)
    }

    /** 当前高度下真正可释放提现的条数（releaseHeight < currentHeight）。 */
    fun getEnableReleaseVoteReadyCount(creator: String, currentHeight: Long): Int {
        val chainType = getChainType()
        return lockRecordDao.getEnableReleaseVoteReadyCount(norm(creator), chainType, currentHeight)
    }

    fun getWithdrawEnableCount(creator: String, currentHeight: Long): Long {
        val chainType = getChainType()
        return lockRecordDao.getWithdrawEnableCount(norm(creator), chainType, currentHeight)
    }

    fun getVoteTotal(creator: String): Int {
        val chainType = getChainType()
        return lockRecordDao.getVoteLockRecordTotal(norm(creator), chainType)
    }

    fun getRecordNum(contract: String, creator: String): Int {
        val chainType = getChainType()
        return lockRecordDao.getLockRecordNum(norm(contract), norm(creator), chainType)
    }

    fun save(datas: List<LockRecordInfo>) {
        val chainType = getChainType()
        // contact / creator 统一小写，避免同一合约因大小写不同产生重复主键行
        lockRecordDao.insert(
            datas.filter { it.id != 0L }.map {
                it.copy(
                    chainType = chainType,
                    contact = it.contact.lowercase(),
                    creator = it.creator.lowercase(),
                )
            }
        )
    }

    fun update(data: LockRecordInfo) {
        val chainType = getChainType()
        lockRecordDao.update(
            data.copy(
                chainType = chainType,
                contact = data.contact.lowercase(),
                creator = data.creator.lowercase(),
            )
        )
    }

    fun delete(lockId: Long, contract: String) {
        val chainType = getChainType()
        lockRecordDao.delete(lockId, contract.lowercase(), chainType)
    }

    fun delete(lockId: List<Long>, contract: String) {
        if (lockId.isEmpty()) return
        val chainType = getChainType()
        val contact = contract.lowercase()
        // Room expands IN (:id) to one bind each; leave room for contact + chainType.
        lockId.chunked(500).forEach { chunk ->
            lockRecordDao.delete(chunk, contact, chainType)
        }
    }

    fun getRecordIds(contract: String, creator: String): List<Long> {
        val chainType = getChainType()
        return lockRecordDao.getLockedIds(norm(contract), norm(creator), chainType)
    }

    fun getEnableReleaseVoteRecordIds(contract: String, currentHeight: Long): List<Long> {
        val chainType = getChainType()
        return lockRecordDao.getEnableReleaseVoteLockedIds(norm(contract), chainType, currentHeight)
    }

    fun getRecordsVoteLockRecord(creator: String): List<LockRecordInfo> {
        val chainType = getChainType()
        return lockRecordDao.getRecordsVoteLockRecord(norm(creator), chainType)
    }

    private fun getChainType(): Int = if (App.localStorage.isSafe4TestNet) 1 else 0

    /** Match save()/update() which persist creator/contact lowercased. */
    private fun norm(address: String): String = address.lowercase()
}