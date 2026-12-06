package io.horizontalsystems.bankwallet.modules.safe4.src20

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.bankwallet.modules.send.SendResult
import io.horizontalsystems.ethereumkit.core.toHexString
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.managers.EvmKitWrapper
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.walletkit.modules.safe4.CustomToken
import io.horizontalsystems.walletkit.modules.safe4.src20.DeployType
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class SRC20PromotionViewModel(
    val type: DeployType,
    val service: SRC20Service,
    val evmKitWrapper: EvmKitWrapper,
    private val customToken: CustomToken,
) : ViewModelUiState<DeployPromotionUIState>() {

    companion object {
        const val MAX_LOGO_BYTES = 128 * 1024
        private const val TAG = "SRC20Promotion"
    }

    private val disposables = CompositeDisposable()
    private var localImage: ByteArray? = null
    private var fee: String? = null

    var showConfirmationDialog = false
    var sendResult by mutableStateOf<SendResult?>(null)
    private val isUpdating = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            service.getLogoPayAmount(type.type)
                .subscribeIO {
                    fee = NodeCovertFactory.formatSafe(it)
                    emitState()
                }?.let {
                    disposables.add(it)
                }
        }
    }

    override fun createState(): DeployPromotionUIState {
        return DeployPromotionUIState(
            fee,
            localImage != null,
            showConfirmationDialog
        )
    }

    /**
     * Accepts raw gallery bytes; compresses/resizes down to [MAX_LOGO_BYTES].
     * Returns false if the image cannot fit the on-chain logo limit.
     */
    fun setImageBytes(image: ByteArray?): Boolean {
        if (image == null) {
            localImage = null
            emitState()
            return false
        }
        val compressed = compressLogo(image) ?: run {
            Log.w(TAG, "logo compress failed, raw=${image.size}")
            localImage = null
            emitState()
            return false
        }
        if (compressed.size > MAX_LOGO_BYTES) {
            Log.w(TAG, "logo still too large after compress: ${compressed.size}")
            localImage = null
            emitState()
            return false
        }
        localImage = compressed
        emitState()
        return true
    }

    fun showConfirm() {
        if (isUpdating.get() || localImage == null) return
        showConfirmationDialog = true
        emitState()
    }

    fun cancel() {
        showConfirmationDialog = false
        emitState()
    }

    fun update() {
        val image = localImage ?: return
        if (!isUpdating.compareAndSet(false, true)) return
        cancel()
        sendResult = SendResult.Sending
        val privateKey = evmKitWrapper.signer?.privateKey?.toHexString()
        if (privateKey == null) {
            isUpdating.set(false)
            sendResult = SendResult.Failed(
                NodeCovertFactory.createCaution(IllegalStateException("Signer unavailable"))
            )
            return
        }

        service.setLogoPayAmount(type.type, privateKey, image)
            .timeout(120, TimeUnit.SECONDS)
            .subscribeIO({
                Log.d(TAG, "setLogo ok tx=$it size=${image.size}")
                runCatching {
                    SyncSafe4Tokens.applyLocalPromotion(customToken, image)
                }.onFailure { Log.e(TAG, "applyLocalPromotion failed", it) }
                // Pull /list/token so other devices/fields catch up when indexer is ready
                runCatching { SyncSafe4Tokens.getTokens() }
                isUpdating.set(false)
                viewModelScope.launch(Dispatchers.Main) {
                    sendResult = SendResult.Sent()
                }
            }, { e ->
                Log.e(TAG, "setLogo failed size=${image.size}", e)
                isUpdating.set(false)
                viewModelScope.launch(Dispatchers.Main) {
                    sendResult = SendResult.Failed(NodeCovertFactory.createCaution(e))
                }
            }).let { disposables.add(it) }
    }

    override fun onCleared() {
        super.onCleared()
        disposables.clear()
    }

    private fun compressLogo(input: ByteArray): ByteArray? {
        if (input.size <= MAX_LOGO_BYTES) return input
        val bitmap = BitmapFactory.decodeByteArray(input, 0, input.size) ?: return null
        var width = bitmap.width
        var height = bitmap.height
        var quality = 85
        repeat(12) {
            val scaled = if (width != bitmap.width || height != bitmap.height) {
                Bitmap.createScaledBitmap(bitmap, width.coerceAtLeast(64), height.coerceAtLeast(64), true)
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val bytes = out.toByteArray()
            if (scaled !== bitmap) scaled.recycle()
            if (bytes.size <= MAX_LOGO_BYTES) {
                if (!bitmap.isRecycled) bitmap.recycle()
                return bytes
            }
            if (quality > 50) {
                quality -= 10
            } else {
                width = (width * 3) / 4
                height = (height * 3) / 4
                quality = 80
            }
        }
        if (!bitmap.isRecycled) bitmap.recycle()
        return null
    }
}
