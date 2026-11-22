package io.horizontalsystems.walletkit.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Parcelable
import android.widget.ImageView
import androidx.annotation.CheckResult
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import coil.load
import io.horizontalsystems.walletkit.core.sorting.FullCoinSortContext
import io.horizontalsystems.walletkit.core.sorting.SortCriterion
import io.horizontalsystems.walletkit.core.sorting.sortedByCriteria
import io.horizontalsystems.walletkit.modules.market.ImageSource
import io.horizontalsystems.walletkit.modules.market.topplatforms.Platform
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.hdwalletkit.Language
import io.horizontalsystems.hodler.LockTimeInterval
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.CoinCategory
import io.horizontalsystems.marketkit.models.CoinInvestment
import io.horizontalsystems.marketkit.models.CoinTreasury
import io.horizontalsystems.marketkit.models.FullCoin
import kotlinx.coroutines.CancellationException
import java.math.BigInteger
import kotlinx.coroutines.delay
import io.reactivex.Flowable
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.disposables.Disposable
import io.reactivex.disposables.Disposables
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.Optional
import kotlinx.coroutines.flow.Flow
import timber.log.Timber

val <T> Optional<T>.orNull: T?
    get() = when {
        isPresent -> get()
        else -> null
    }

val Platform.iconUrl: String
    get() = "https://cdn.blocksdecoded.com/blockchain-icons/32px/$uid@3x.png"

val String.coinIconUrl: String
    get() = "https://cdn.blocksdecoded.com/coin-icons/32px/$this@3x.png"

val String.fiatIconUrl: String
    get()= "https://cdn.blocksdecoded.com/fiat-icons/$this@3x.png"

val CoinCategory.imageUrl: String
    get() = "https://cdn.blocksdecoded.com/category-icons/$uid@3x.png"

val CoinInvestment.Fund.logoUrl: String
    get() = "https://cdn.blocksdecoded.com/fund-icons/$uid@3x.png"

val CoinTreasury.logoUrl: String
    get() = "https://cdn.blocksdecoded.com/treasury-icons/$fundUid@3x.png"

fun List<FullCoin>.sortedByFilter(filter: String): List<FullCoin> {
    val base = listOf(SortCriterion.MarketCapRank, SortCriterion.NameAscending)
    val criteria = if (filter.isNotBlank()) listOf(SortCriterion.FilterRelevance) + base else base
    return sortedByCriteria(criteria, FullCoinSortContext(filter = filter))
}

val Language.displayNameStringRes: Int
    get() = when (this) {
        Language.English -> R.string.Language_English
        Language.Japanese -> R.string.Language_Japanese
        Language.Korean -> R.string.Language_Korean
        Language.Spanish -> R.string.Language_Spanish
        Language.SimplifiedChinese -> R.string.Language_SimplifiedChinese
        Language.TraditionalChinese -> R.string.Language_TraditionalChinese
        Language.French -> R.string.Language_French
        Language.Italian -> R.string.Language_Italian
        Language.Czech -> R.string.Language_Czech
        Language.Portuguese -> R.string.Language_Portuguese
    }

// String

fun String.hexToByteArray(): ByteArray {
    return ByteArray(this.length / 2) {
        this.substring(it * 2, it * 2 + 2).toInt(16).toByte()
    }
}

// ByteArray

fun ByteArray.toRawHexString(): String {
    return this.joinToString(separator = "") {
        it.toInt().and(0xff).toString(16).padStart(2, '0')
    }
}

// BigInteger

private const val PRIVATE_KEY_SIZE = 32

// secp256k1 private key as raw 32-byte big-endian, the form iOS backups and key screens use;
// BigInteger.toByteArray() yields 33 bytes (sign byte) or fewer than 32 (leading zeros)
fun BigInteger.toPrivateKeyBytes(): ByteArray {
    require(signum() >= 0 && bitLength() <= PRIVATE_KEY_SIZE * 8) { "Invalid private key" }
    val raw = toByteArray()
    return when {
        raw.size == PRIVATE_KEY_SIZE -> raw
        raw.size > PRIVATE_KEY_SIZE -> raw.copyOfRange(raw.size - PRIVATE_KEY_SIZE, raw.size)
        else -> ByteArray(PRIVATE_KEY_SIZE - raw.size) + raw
    }
}

fun ByteArray?.toHexString(): String {
    val rawHex = this?.toRawHexString() ?: return ""
    return "0x$rawHex"
}

fun String.stripHexPrefix(): String = removePrefix("0x")

fun String.hexStringToByteArray(): ByteArray {
    val cleaned = removePrefix("0x")
    require(cleaned.length % 2 == 0) { "Invalid hex string length" }
    return ByteArray(cleaned.length / 2) { i ->
        ((Character.digit(cleaned[i * 2], 16) shl 4) + Character.digit(cleaned[i * 2 + 1], 16)).toByte()
    }
}

fun String.hexStringToByteArrayOrNull(): ByteArray? = try {
    hexStringToByteArray()
} catch (e: Exception) {
    null
}

fun LockTimeInterval?.stringResId(): Int {
    return when (this) {
        LockTimeInterval.month_1 -> R.string.Send_LockTime_Month_1
        LockTimeInterval.month_3 -> R.string.Send_LockTime_Month_3
        LockTimeInterval.month_6 -> R.string.Send_LockTime_Month_6
        LockTimeInterval.month_9 -> R.string.Send_LockTime_Month_9
        LockTimeInterval.year_1 -> R.string.Send_LockTime_Year
        LockTimeInterval.year_3 -> R.string.Send_LockTime_Year_3
        LockTimeInterval.year_5 -> R.string.Send_LockTime_Year_5
        LockTimeInterval.year_10 -> R.string.Send_LockTime_Year_10
        null -> R.string.Send_LockTime_Off
    }
}

@CheckResult
fun <T> Observable<T>.subscribeIO(onNext: (t: T) -> Unit): Disposable {
    return this
        .subscribeOn(Schedulers.io())
        .observeOn(Schedulers.io())
        .subscribe(onNext)
}

@CheckResult
fun <T> Observable<T>.subscribeIO(
    onSuccess: (t: T) -> Unit,
    onError: (e: Throwable) -> Unit
): Disposable {
    return this
        .subscribeOn(Schedulers.io())
        .observeOn(Schedulers.io())
        .subscribe(onSuccess, onError)
}

@CheckResult
fun <T> Flowable<T>.subscribeIO(onNext: (t: T) -> Unit): Disposable {
    return this
        .subscribeOn(Schedulers.io())
        .observeOn(Schedulers.io())
        .subscribe(onNext)
}

@CheckResult
fun <T> kotlinx.coroutines.flow.Flow<T>.subscribeIO(onNext: (t: T) -> Unit): Disposable {
    val job = SupervisorJob()
    val scope = CoroutineScope(Dispatchers.IO) + job
    scope.launch {
        collect { onNext(it) }
    }
    return Disposables.fromAction { job.cancel() }
}

@CheckResult
fun <T> Single<T>.subscribeIO(
    onSuccess: (t: T) -> Unit,
    onError: (e: Throwable) -> Unit
): Disposable {
    return this
        .subscribeOn(Schedulers.io())
        .observeOn(Schedulers.io())
        .subscribe(onSuccess, onError)
}

@CheckResult
fun <T> Single<T>.subscribeIO(onSuccess: (t: T) -> Unit): Disposable {
    return this
        .subscribeOn(Schedulers.io())
        .observeOn(Schedulers.io())
        .subscribe(onSuccess)
}

fun String.shorten(characters: Int = 4): String {
    val prefixes = listOf("0x", "bc", "bnb", "ltc", "bitcoincash:", "ecash:", "xpub", "ypub", "zpub")

    var prefix = ""
    for (p in prefixes) {
        if (this.startsWith(p)) {
            prefix = p
            break
        }
    }

    val withoutPrefix = this.removePrefix(prefix)

    return if (withoutPrefix.length > characters * 2)
        prefix + withoutPrefix.take(characters) + "..." + withoutPrefix.takeLast(characters)
    else
        this
}

suspend fun <T> retryWhen(
    times: Int,
    predicate: suspend (cause: Throwable) -> Boolean,
    block: suspend () -> T
): T {
    repeat(times - 1) {
        try {
            return block()
        } catch (e: Throwable) {
            if (!predicate(e)) {
                throw e
            }
        }
        delay(1000)
    }
    return block()
}

val BlockchainType.blockTime : Long?
    get() = when (this) {
        BlockchainType.Ethereum -> 12
        BlockchainType.SafeFour,
        BlockchainType.BinanceSmartChain,
        BlockchainType.Tron,
            -> 3

        BlockchainType.Polygon,
        BlockchainType.Avalanche,
        BlockchainType.Optimism,
        BlockchainType.ArbitrumOne,
        BlockchainType.Fantom,
        BlockchainType.Base,
        BlockchainType.ZkSync,
        BlockchainType.RobinhoodChain,
            -> 2

        // Arc produces sub-second blocks
        BlockchainType.Arc -> 1

        BlockchainType.Gnosis,
        BlockchainType.Stellar,
        BlockchainType.Ton,
            -> 5

        // XRPL ledgers close every 3-5 seconds
        BlockchainType.Xrp -> 4

        // NEAR produces a block about every 0.6 seconds
        BlockchainType.Near -> 1

        BlockchainType.Bitcoin,
        BlockchainType.BitcoinCash,
        BlockchainType.ECash,
            -> 600

        BlockchainType.Dash,
        BlockchainType.Litecoin,
            -> 150

        BlockchainType.Zcash -> 75

        BlockchainType.Monero -> 120

        BlockchainType.Zano -> 60

        BlockchainType.ArbitrumOne -> 1

        else -> null
    }

/**
 * Collects the flow, containing non-cancellation failures from both the upstream flow and
 * the [action] handler, so one bad update or a failing source cannot cancel sibling
 * coroutines in a shared scope. A handler failure keeps the collector alive; an upstream
 * failure ends this collector only.
 */
suspend fun <T> Flow<T>.collectSafely(action: suspend (T) -> Unit) {
    try {
        collect { value ->
            try {
                action(value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "collectSafely: update handler failed")
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "collectSafely: upstream flow failed")
    }
}
