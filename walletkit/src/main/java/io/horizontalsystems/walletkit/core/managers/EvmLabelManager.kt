package io.horizontalsystems.walletkit.core.managers

import android.util.Log
import com.anwang.utils.Safe4Contract
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.providers.EvmLabelProvider
import io.horizontalsystems.walletkit.core.providers.Translator
import io.horizontalsystems.walletkit.core.shorten
import io.horizontalsystems.walletkit.core.storage.EvmAddressLabelDao
import io.horizontalsystems.walletkit.core.storage.EvmMethodLabelDao
import io.horizontalsystems.walletkit.core.storage.SyncerStateDao
import io.horizontalsystems.walletkit.core.toHexString
import io.horizontalsystems.walletkit.core.toRawHexString
import io.horizontalsystems.walletkit.entities.EvmAddressLabel
import io.horizontalsystems.walletkit.entities.EvmMethodLabel
import io.horizontalsystems.walletkit.entities.SyncerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

class EvmLabelManager(
    private val provider: EvmLabelProvider,
    private val addressLabelDao: EvmAddressLabelDao,
    private val methodLabelDao: EvmMethodLabelDao,
    private val syncerStateStorage: SyncerStateDao
) {
    private val keyMethodLabelsTimestamp = "evm-label-manager-method-labels-timestamp"
    private val keyAddressLabelsTimestamp = "evm-label-manager-address-labels-timestamp"

    private val singleDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val coroutineScope = CoroutineScope(singleDispatcher)

    fun sync() {
        coroutineScope.launch {
            try {
                val updatesStatus = provider.updatesStatus()
                syncMethodLabels(updatesStatus.evmMethodLabels)
                syncAddressLabels(updatesStatus.addressLabels)
            } catch (e: Exception) {
                Log.e("EvmLabelManager", "sync() error: ${e.message}", e)
            }
        }
    }

    fun methodLabel(input: ByteArray, to: String? = ""): String? {
        val methodId = input.take(4).toByteArray().toHexString()
        return when (methodId) {
            "0x03c4c7f3" -> Translator.getString(R.string.Method_Vote_Super_Node)
            "0xc54256ed" -> Translator.getString(R.string.Method_Create_Proposal)
            "0xb384abef" -> Translator.getString(R.string.Method_Create_Proposal_Vote)
            "0xa57afda4" -> {
                var isUnion = false
                try {
                    isUnion = NodeRegister.decodeCreateSuperNode(input.toRawHexString())[0].value as Boolean
                } catch (_: Exception) {
                }
                if (isUnion) {
                    Translator.getString(R.string.Method_Create_Super_Node_Union)
                } else {
                    Translator.getString(R.string.Method_Create_Super_Node)
                }
            }
            "0x082ed4d5" -> if (to == Safe4Contract.SuperNodeLogicContractAddr) {
                var isUnion = false
                try {
                    isUnion = NodeRegister.decodeCreateSuperNode(input.toRawHexString())[0].value as Boolean
                } catch (_: Exception) {
                }
                if (isUnion) {
                    Translator.getString(R.string.Method_Create_Super_Node_Union)
                } else {
                    Translator.getString(R.string.Method_Create_Super_Node)
                }
            } else {
                var isUnion = false
                try {
                    isUnion = NodeRegister.decodeCreateMasterNode(input.toRawHexString())[0].value as Boolean
                } catch (_: Exception) {
                }
                if (isUnion) {
                    Translator.getString(R.string.Method_Create_Master_Node_Union)
                } else {
                    Translator.getString(R.string.Method_Create_Master_Node)
                }
            }
            "0x7255acae" -> Translator.getString(R.string.Method_Change_Enode)
            "0x45ca25ed" -> Translator.getString(R.string.Method_Change_Name)
            "0x1ed6f423" -> Translator.getString(R.string.Method_Change_Desc)
            "0xefe08a7d" -> Translator.getString(R.string.Method_Change_Address)
            "0x978a11d1" -> if (to == Safe4Contract.SuperNodeLogicContractAddr)
                Translator.getString(R.string.Method_Join_Super_Node)
            else Translator.getString(R.string.Method_Join_Master_Node)
            "0xc28423ec",
            "0x3ccfd60b" -> Translator.getString(R.string.Method_Withdraw)
            "0x092c8749" -> Translator.getString(R.string.Method_Vote_Super_Node)
            "0xcd9d6fca" -> Translator.getString(R.string.Method_Income)
            "0x8e5cd5ec",
            "0xdb5b287d",
            "0x2b56909b" -> Translator.getString(R.string.Method_Redeem_Available)
            "0xe70c2626",
            "0x3ecc9516",
            "0x8000e9a6" -> Translator.getString(R.string.Method_Redeem_MasterNode)
            "0xd885085f",
            "0x4c9e906a",
            "0x43594feb",
            "0x6d5b08d3" -> Translator.getString(R.string.Method_Redeem_Locked)
            "0xa6aa19d2" -> Translator.getString(R.string.Method_Node_Status_Upload)
            "0x60806040" -> Translator.getString(R.string.Method_Node_Contract_Deployment)
            "0x38e06620" -> Translator.getString(R.string.Method_Add_Lock_Day)
            "0xe8e33700",
            "0xf305d719",
            // Uniswap/Pancake V3 NPM: mint / increaseLiquidity
            "0x88316456",
            "0x219f5d17" -> Translator.getString(R.string.Method_Add_Liquidity)
            // V2 remove + V3 NPM decreaseLiquidity / collect
            "0xbaa2abde",
            "0x2195995c",
            "0x0c49ccbe",
            "0xfc6f7865" -> Translator.getString(R.string.Method_Remove_Liquidity)
            // V3 NPM multicall — inspect inner selectors when possible
            "0xac9650d8",
            "0x5ae401dc" -> labelV3Multicall(input, to)
                ?: methodLabelDao.get(methodId.lowercase())?.label
            "0x2e1a7d4d",
            "0xd0e30db0" -> Translator.getString(R.string.SAFE4_Swap_Tx_Title)
            "0x9c4ee6bf" -> Translator.getString(R.string.Safe4_Line_Locked)
            "0x198581a5" -> Translator.getString(R.string.SRC20_Info_Promotion)
            "0x40c10f19",
            "0x61016060" -> Translator.getString(R.string.SRC20_Deploy_Title)
            // burn(uint256): NPM burn = remove liquidity; otherwise SRC20 destroy
            "0x42966c68" -> if (isV3PositionManager(to)) {
                Translator.getString(R.string.Method_Remove_Liquidity)
            } else {
                Translator.getString(R.string.SRC20_Info_Destroy)
            }
            "0x8d6dbe42" -> Translator.getString(R.string.Super_Node_Modify_IncentivePlan)
            "0x9fbe5cc5" -> Translator.getString(R.string.RemoveVote)
            // SRC20LockFactory.lock (legacy) vs batchLock (linear)
            "0x4b86c225" -> Translator.getString(R.string.Method_SRC20_Lock)
            "0x10acf255" -> Translator.getString(R.string.Method_SRC20_Linear_Lock)
            "0x49530e18" -> Translator.getString(R.string.Method_USDT_Cross)
            else -> methodLabelDao.get(methodId.lowercase())?.label
        }
    }

    private fun isV3PositionManager(to: String?): Boolean {
        val addr = to?.lowercase() ?: return false
        return addr == PANCAKE_V3_NPM || addr == UNISWAP_V3_NPM
    }

    /**
     * multicall(bytes[]) on a V3 position manager usually wraps mint / increase / decrease.
     * Prefer the inner liquidity label when a known selector appears in the payload.
     */
    private fun labelV3Multicall(input: ByteArray, to: String?): String? {
        if (!isV3PositionManager(to)) return null
        val hex = input.toRawHexString().lowercase()
        return when {
            hex.contains("88316456") || hex.contains("219f5d17") ->
                Translator.getString(R.string.Method_Add_Liquidity)
            hex.contains("0c49ccbe") || hex.contains("fc6f7865") || hex.contains("42966c68") ->
                Translator.getString(R.string.Method_Remove_Liquidity)
            else -> Translator.getString(R.string.Method_Add_Liquidity)
        }
    }

    companion object {
        private const val PANCAKE_V3_NPM = "0x46a15b0b27311cedf172ab29e4f4766fbe7f4364"
        private const val UNISWAP_V3_NPM = "0xc36442b4a4522e871399cd717abdd847ab11fe88"
    }

    private fun addressLabel(address: String): String? {
        return addressLabelDao.get(address.lowercase())?.label
    }

    fun mapped(address: String): String {
        return addressLabel(address) ?: address.shorten()
    }

    private suspend fun syncAddressLabels(timestamp: Long) {
        val lastSyncTimestamp = syncerStateStorage.get(keyAddressLabelsTimestamp)?.value?.toLongOrNull()
        if (lastSyncTimestamp == timestamp) return

        val addressLabels = provider.evmAddressLabels()
        addressLabelDao.update(addressLabels.map { EvmAddressLabel(it.address.lowercase(), it.label) })

        syncerStateStorage.insert(SyncerState(keyAddressLabelsTimestamp, timestamp.toString()))
    }

    private suspend fun syncMethodLabels(timestamp: Long) {
        val lastSyncTimestamp = syncerStateStorage.get(keyMethodLabelsTimestamp)?.value?.toLongOrNull()
        if (lastSyncTimestamp == timestamp) return

        val methodLabels = provider.evmMethodLabels()
        methodLabelDao.update(methodLabels.map { EvmMethodLabel(it.methodId.lowercase(), it.label) })

        syncerStateStorage.insert(SyncerState(keyMethodLabelsTimestamp, timestamp.toString()))
    }

}
