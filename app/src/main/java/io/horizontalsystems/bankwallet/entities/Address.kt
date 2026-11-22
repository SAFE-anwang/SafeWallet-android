package io.horizontalsystems.bankwallet.entities

import android.os.Parcelable
import io.horizontalsystems.bitcoincore.core.purpose
import io.horizontalsystems.bitcoincore.transactions.scripts.ScriptType
import io.horizontalsystems.hdwalletkit.HDWallet
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.TokenType
import kotlinx.parcelize.Parcelize

@Parcelize
open class Address(
    val hex: String,
    val domain: String? = null,
    val blockchainType: BlockchainType? = null,
) : Parcelable {
    val title: String
        get() = domain ?: hex
}

@Parcelize
class MoneroWatchAddress(
    val address: String,
    val viewKey: String,
    val height: Long?
): Address(address, blockchainType = BlockchainType.Monero)

class BitcoinAddress(
    hex: String,
    domain: String?,
    blockchainType: BlockchainType?,
    val scriptType: ScriptType
) : Address(hex, domain, blockchainType)

private val ScriptType.derivation: TokenType.Derivation
    get() = when (this.purpose!!) {
        HDWallet.Purpose.BIP44 -> TokenType.Derivation.Bip44
        HDWallet.Purpose.BIP49 -> TokenType.Derivation.Bip49
        HDWallet.Purpose.BIP84 -> TokenType.Derivation.Bip84
        HDWallet.Purpose.BIP86 -> TokenType.Derivation.Bip86
    }

val BitcoinAddress.tokenType: TokenType
    get() = when (this.blockchainType) {
        BlockchainType.Bitcoin -> TokenType.Derived(this.scriptType.derivation)
        BlockchainType.BitcoinCash -> TokenType.AddressTyped(TokenType.AddressType.Type145)
        BlockchainType.ECash -> TokenType.Native
        BlockchainType.Litecoin -> TokenType.Derived(this.scriptType.derivation)
        BlockchainType.Dash -> TokenType.Native
        BlockchainType.Dogecoin -> TokenType.Native

        BlockchainType.Zcash,
        BlockchainType.Ethereum,
        BlockchainType.BinanceSmartChain,
        BlockchainType.Polygon,
        BlockchainType.Avalanche,
        BlockchainType.Optimism,
        BlockchainType.Base,
        BlockchainType.ZkSync,
        BlockchainType.ArbitrumOne,
        BlockchainType.Arc,
        BlockchainType.Mayachain,
        BlockchainType.Near,
        BlockchainType.RobinhoodChain,
        BlockchainType.Safe,
        BlockchainType.SafeFour,
        BlockchainType.Solana,
        BlockchainType.Gnosis,
        BlockchainType.Fantom,
        BlockchainType.Tron,
        BlockchainType.Ton,
        BlockchainType.Stellar,
        BlockchainType.Monero,
        BlockchainType.Zano,
        BlockchainType.Thorchain,
        BlockchainType.Xrp,
        is BlockchainType.Unsupported,
        null -> TokenType.Unsupported("", "")
    }

fun Address.toWalletKit(): io.horizontalsystems.walletkit.entities.Address = when (this) {
    is MoneroWatchAddress -> io.horizontalsystems.walletkit.entities.MoneroWatchAddress(address, viewKey, height)
    is BitcoinAddress -> io.horizontalsystems.walletkit.entities.BitcoinAddress(
        hex,
        domain,
        blockchainType,
        scriptType.derivation,
    )
    else -> io.horizontalsystems.walletkit.entities.Address(hex, domain, blockchainType)
}

fun DataState<Address>.toWalletKitAddressState(): io.horizontalsystems.walletkit.entities.DataState<io.horizontalsystems.walletkit.entities.Address> =
    when (this) {
        is DataState.Success -> io.horizontalsystems.walletkit.entities.DataState.Success(data.toWalletKit())
        is DataState.Error -> io.horizontalsystems.walletkit.entities.DataState.Error(error)
        DataState.Loading -> io.horizontalsystems.walletkit.entities.DataState.Loading
    }

fun Address?.getEthereumKitAddress(): io.horizontalsystems.ethereumkit.models.Address? {
    val hex = this?.hex ?: return null

    return try {
        io.horizontalsystems.ethereumkit.models.Address(hex)
    } catch (err: Exception) {
        null
    }
}
