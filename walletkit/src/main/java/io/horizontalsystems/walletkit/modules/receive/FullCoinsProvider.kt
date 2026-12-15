package io.horizontalsystems.walletkit.modules.receive

import io.horizontalsystems.marketkit.SafeExtend
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Coin
import io.horizontalsystems.marketkit.models.FullCoin
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.marketkit.models.TokenQuery
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.EvmKitAccess
import io.horizontalsystems.walletkit.core.Src20LogoResolver
import io.horizontalsystems.walletkit.core.address.EvmAddressValidator
import io.horizontalsystems.walletkit.core.customCoinUid
import io.horizontalsystems.walletkit.core.isCustom
import io.horizontalsystems.walletkit.core.managers.MarketKitWrapper
import io.horizontalsystems.walletkit.core.nativeTokenQueries
import io.horizontalsystems.walletkit.core.sortedByFilter
import io.horizontalsystems.walletkit.core.supportedCoinManager
import io.horizontalsystems.walletkit.core.supports
import io.horizontalsystems.walletkit.entities.Account
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.safe4.CustomToken

class FullCoinsProvider(
    private val marketKit: MarketKitWrapper,
    val activeAccount: Account,
    // false: offer coins the account can't hold too (swap "You Get" side — such
    // swaps are delivered to an external recipient address)
    private val filterByAccountSupport: Boolean = true,
) {
    private var activeWallets = listOf<Wallet>()
    private var predefinedTokens = listOf<Token>()

    private var query: String? = null

    fun setActiveWallets(wallets: List<Wallet>) {
        activeWallets = wallets

        updatePredefinedTokens()
    }

    private fun updatePredefinedTokens() {
        // Include SAFE3 (BlockchainType.Safe) via supportedCoinManager; restore list uses
        // `supported` which excludes SAFE3 (matches safewallet3).
        val allowedBlockchainTypes =
            BlockchainType.supportedCoinManager.filter {
                !filterByAccountSupport || it.supports(activeAccount.type)
            }
        val tokenQueries = allowedBlockchainTypes
            .map { it.nativeTokenQueries }
            .flatten()
        val supportedNativeTokens = marketKit.tokens(tokenQueries)
        val activeTokens = activeWallets.map { it.token }
        val activeUids = activeTokens.map { it.coin.uid }
        // own issued SRC20 + promoted (logo) SRC20 in coin manager.
        val receiveAddress = EvmKitAccess
            .getReceiveAddressHex(activeAccount, BlockchainType.SafeFour)
            ?.lowercase()
        val deployToken = App.appDatabase.customTokenDao().getAll()
            .filter {
                val creator = it.creator.lowercase()
                creator == receiveAddress ||
                    (creator != receiveAddress && it.logoURI.isNotBlank())
            }
            .map { getToken(it) }
            .filter { it.coin.uid !in activeUids }
        // Re-seed built-ins in case SRC20 sync previously wiped WSAFE TokenEntity.
        marketKit.ensureSafeFourDisplay()
        // Built-in Safe4USDT + official SAFE SRC20 (WSAFE 0x…1101) — always offer in 代币管理.
        val safe4BuiltIns = marketKit.tokens(
            listOf(
                TokenQuery(
                    BlockchainType.SafeFour,
                    TokenType.Eip20(SafeExtend.currentSafe4UsdtAddress)
                ),
                TokenQuery(
                    BlockchainType.SafeFour,
                    TokenType.Eip20(SafeExtend.SAFE4_WSAFE_ADDRESS)
                ),
            )
        ).filter { it.coin.uid !in activeUids }
        predefinedTokens = activeTokens + supportedNativeTokens + safe4BuiltIns + deployToken
    }

    private fun getToken(tokenInfo: CustomToken): Token {
        val tokenQuery = TokenQuery(BlockchainType.SafeFour, TokenType.Eip20(tokenInfo.address.lowercase()))
        val coinUid = tokenQuery.customCoinUid
        val logo = tokenInfo.logoURI.takeIf { it.isNotBlank() }
            ?: Src20LogoResolver.resolve(coinUid)?.takeIf { it.isNotBlank() }
        val coin = Coin(
            uid = coinUid,
            name = tokenInfo.name,
            code = tokenInfo.symbol,
            marketCapRank = null,
            coinGeckoId = null,
            image = logo
        )
        return Token(
            coin = coin,
            blockchain = Blockchain(BlockchainType.SafeFour, tokenInfo.name, tokenInfo.address),
            type = tokenQuery.tokenType,
            decimals = tokenInfo.decimals.toIntOrNull() ?: 18
        )
    }

    fun setQuery(q: String) {
        query = q
    }

    fun getItems(): List<FullCoin> {
        val tmpQuery = query

        val (customTokens, regularTokens) = predefinedTokens.partition { it.isCustom }

        val fullCoins = if (tmpQuery.isNullOrBlank()) {
            val coinUids = regularTokens.map { it.coin.uid }
            customTokens.map { it.fullCoin } + marketKit.fullCoins(coinUids)
        } else if (isContractAddress(tmpQuery)) {
            // 合约地址搜索：仅命中已启用 / 已同步可见的代币。
            // 未推广且非发行钱包的代币不在此处露出；请走「添加代币」链上查询。
            val customFullCoins = customTokens
                .filter {
                    val type = it.type
                    type is TokenType.Eip20 && type.address.contains(tmpQuery, true)
                }
                .map { it.fullCoin }

            customFullCoins + marketKit.tokens(tmpQuery).map { it.fullCoin }
                .filter { isVisibleSafe4Token(it) }
        } else {
            val customFullCoins = customTokens
                .filter {
                    val coin = it.coin
                    coin.name.contains(tmpQuery, true) || coin.code.contains(tmpQuery, true)
                }
                .map { it.fullCoin }

            customFullCoins + marketKit.fullCoins(tmpQuery, 100)
                .filter { isVisibleSafe4Token(it) }
        }

        return fullCoins
            .sortedByFilter(tmpQuery ?: "")
            .filter { fullCoin ->
                fullCoin.tokens.any { token ->
                    if (filterByAccountSupport) {
                        token.blockchainType.supports(activeAccount.type)
                    } else {
                        token.blockchainType in BlockchainType.supportedCoinManager
                    }
                }
            }
            .let { filtered ->
                if (tmpQuery.isNullOrBlank()) {
                    filtered.sortedByDescending { fullCoin ->
                        activeWallets.any { it.coin == fullCoin.coin }
                    }
                } else {
                    filtered
                }
            }
    }

    /**
     * SAFE4 SRC20：未设置 logo（未推广）不出现在币种管理搜索中；
     * 已手动加入余额的除外。可通过「添加代币」合约地址手动加入。
     * Built-ins (Safe4USDT, official WSAFE under safe4-coin) are always visible.
     * Fake “SAFE” custom SRC20s (same code, wrong contract) stay hidden.
     */
    private fun isVisibleSafe4Token(fullCoin: FullCoin): Boolean {
        if (fullCoin.coin.uid == "Safe4USDT" || fullCoin.coin.uid == "safe4-coin") return true

        val safe4Eip20 = fullCoin.tokens.filter {
            it.blockchainType == BlockchainType.SafeFour && it.type is TokenType.Eip20
        }
        if (safe4Eip20.isEmpty()) return true

        if (activeWallets.any { it.coin.uid == fullCoin.coin.uid }) return true

        // Built-in USDT / WSAFE must not be treated as ungated SRC20
        if (safe4Eip20.any {
                val address = (it.type as TokenType.Eip20).address
                SafeExtend.isSafeUsdt(address) || SafeExtend.isSafeWsafe(address)
            }
        ) {
            return true
        }

        // Do not surface non-official Safe4 tokens that masquerade as SAFE
        if (fullCoin.coin.code.equals("SAFE", ignoreCase = true) ||
            fullCoin.coin.name.equals("SAFE", ignoreCase = true)
        ) {
            return false
        }

        val registered = App.appDatabase.customTokenDao().getAll()
        return safe4Eip20.any { token ->
            val address = (token.type as TokenType.Eip20).address
            registered.any {
                it.address.equals(address, ignoreCase = true) && it.logoURI.isNotBlank()
            }
        }
    }

    private fun isContractAddress(filter: String) = try {
        EvmAddressValidator.validate(filter)
        true
    } catch (e: EvmAddressValidator.AddressValidationException) {
        false
    }

}
