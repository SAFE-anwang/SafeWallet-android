package io.horizontalsystems.walletkit.modules.dapp

import android.annotation.SuppressLint
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.util.Base64
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.navGraphViewModels
import android.util.Log
import android.webkit.WebViewClient.ERROR_CONNECT
import android.webkit.WebViewClient.ERROR_HOST_LOOKUP
import android.webkit.WebViewClient.ERROR_PROXY_AUTHENTICATION
import android.webkit.WebViewClient.ERROR_TIMEOUT
import android.content.Context
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.*
import io.horizontalsystems.walletkit.core.getInputX
import io.horizontalsystems.walletkit.core.slideFromBottom
import io.horizontalsystems.walletkit.core.utils.ModuleField
import io.horizontalsystems.walletkit.databinding.FragmentDappBrowseBinding
import io.horizontalsystems.walletkit.modules.main.MainModule
import io.horizontalsystems.walletkit.modules.sendtokenselect.PrefilledData
import io.horizontalsystems.walletkit.modules.walletconnect.AuthEvent
import io.horizontalsystems.walletkit.modules.walletconnect.SignEvent
import io.horizontalsystems.walletkit.modules.walletconnect.WCDelegate
import io.horizontalsystems.walletkit.modules.walletconnect.session.WCSessionModule
import io.horizontalsystems.walletkit.modules.walletconnect.WCViewModel
import io.horizontalsystems.walletkit.modules.walletconnect.list.WalletConnectListModule
import io.horizontalsystems.walletkit.modules.walletconnect.list.WalletConnectListViewModel
import io.horizontalsystems.walletkit.modules.walletconnect.session.WCSessionViewModel
import androidx.appcompat.app.AlertDialog
import io.horizontalsystems.core.SingleLiveEvent
import io.horizontalsystems.core.findNavController
import io.horizontalsystems.core.setNavigationResult
import io.horizontalsystems.dapp.core.HSDAppAppMetaData
import io.horizontalsystems.dapp.core.HSDAppRequest
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.reactivex.Scheduler
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.parcelize.Parcelize
import org.json.JSONArray
import java.net.URLDecoder

class DAppBrowseFragment: BaseFragment(){

//    private lateinit  var baseViewModel : WalletConnectViewModel
    /*private val wc2MainViewModel by viewModels<WC2MainViewModel> {
        WC2MainViewModel.Factory()
    }*/
/*    private val viewModel by viewModels<WCSessionViewModel> {
        Log.e("connectWallet", "DAppBrowseFragment")
        val input = arguments?.getInputX<WCSessionModule.Input>()
        WCSessionModule.Factory(input?.sessionTopic)
    }*/

    private var viewModel: WCSessionViewModel? = null

    private val walletConnectListViewModel by viewModels<WalletConnectListViewModel> {
        io.horizontalsystems.walletkit.modules.walletconnect.list.WalletConnectListModule.Factory()
    }

    private val HISTORY_KEY = "dapp_history"
    private var _binding: FragmentDappBrowseBinding? = null
    private val binding get() = _binding!!

    private lateinit var webView: WebView
    private var urlString: String = ""


    private val disposables = CompositeDisposable()
    private val errorLiveEvent = SingleLiveEvent<String?>()

    private var autoConnect = true
    private var isConnecting = false
    private var isShowWarning = false

    /** Web3 JS Bridge for window.ethereum injection */
    private var web3Bridge: DAppWeb3Bridge? = null
    /** Phantom-compatible bridge for window.solana (multi-chain dApps like PancakeSwap) */
    private var solanaBridge: DAppSolanaBridge? = null
    private var isProviderInjected = false
    private var isSolanaProviderInjected = false
    /** Avoid repeatedly tearing down WC while Solana connect is retried. */
    private var detachedWcForSolana = false

    var adapter: DAppHistoryAdapter? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        MainModule.isOpenDapp = true
        _binding = FragmentDappBrowseBinding.inflate(inflater, container, false)
        val view = binding.root
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initUI()

        val wcViewModel = WCViewModel()
        wcViewModel.walletEvents
                .flowWithLifecycle(lifecycle, Lifecycle.State.STARTED)
                .onEach { event ->
                    when (event) {
                        is SignEvent.SessionProposal -> {
                            val input = arguments?.getInputX<WCSessionModule.Input>()
                            viewModel = WCSessionViewModel(
                                App.wcSessionManager,
                                App.connectivityManager,
                                App.accountManager.activeAccount,
                                input?.sessionTopic,
                                wcManager = App.wcManager,
                                networkManager = App.networkManager,
                                appConfigProvider = App.appConfigProvider,
                                paidActionSettingsManager = App.paidActionSettingsManager
                            )
                            viewModel?.connect()
                        }
                        is SignEvent.SessionRequest -> {
                            // Handled by MainActivity while isOpenDapp so the confirm dialog
                            // stacks above this WebView (MainFragment Compose is paused here).
                        }

                        is SignEvent.Disconnect -> {
                            // WalletConnect (eip155) drops when Pancake switches UI to Solana.
                            // Keep injected providers and actively promote window.solana so
                            // AppKit stops showing the WC connector on Solana network.
                            isConnecting = false
                            autoConnect = true
                            Log.d("DAppBrowse", "WC Disconnect — promoting Solana provider")
                            promoteSolanaConnection(force = true)
                        }

                        is AuthEvent.OnRequest -> {
                        }

                        else -> Unit
                    }
                }
                .launchIn(lifecycleScope)
    }

    private fun initUI() {
        binding.dappToolbar.setNavigationOnClickListener {
            findNavController().popBackStack()
        }
        binding.back.setOnClickListener {
            findNavController().popBackStack()
        }
        binding.refreshView.setOnClickListener {
            var inputContent = binding.inputWebUrl.text.toString()
            if (inputContent.isEmpty()) return@setOnClickListener
            if (!isShowWarning) {
                isShowWarning = true
                showAlert(inputContent)
                return@setOnClickListener
            }

            webView.loadUrl(checkUrl(inputContent))
        }
        binding.inputWebUrl.setOnEditorActionListener { textView, i, keyEvent ->
            if (i == EditorInfo.IME_ACTION_GO || i == EditorInfo.IME_ACTION_DONE) {
                var inputContent = binding.inputWebUrl.text.toString()
                if (inputContent.isEmpty()) return@setOnEditorActionListener false
                if (!isShowWarning) {
                    isShowWarning = true
                    showAlert(inputContent)
                } else {
                    webView.loadUrl(checkUrl(inputContent))
                    saveHistory(checkUrl(inputContent))
                    hideHistory()
                }
            }
            false
        }
        val input = findNavController().requireInput<Input>()
        val url = input.url
        val name = input.name
        val isInput = input.isInput?.let {
            binding.dappToolbar.visibility = if (it) View.GONE else View.VISIBLE
            binding.layoutInput.visibility = if (it) View.VISIBLE else View.GONE
            binding.layoutHistory.visibility = if (it) View.VISIBLE else View.GONE
        }
        binding.inputWebUrl.setText(url)
        binding.dappToolbar.title = name
        binding.progressBar.progress = 0

        // Initialize Web3 bridge for JS wallet injection
        if (url.isNotEmpty()) {
            initWeb3Bridge(url)
        }

        addWebView()
        if (url.isNotEmpty()) {
            urlString = url
            webView.loadUrl(url)
        }

        //监听返回键
        var callback = object: OnBackPressedCallback(
            true // default to enabled
        ) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    findNavController().popBackStack()
                }
            }

        }
        //获取Activity的返回键分发器添加回调
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            callback)

        errorLiveEvent.observe(viewLifecycleOwner, Observer { errorMsg ->
            errorMsg?.let {
                Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            }
        })

        initHistoryView()
    }

    private fun checkUrl(url: String):String {
        var newUrl = url
        if (newUrl.startsWith("http://")) {
            newUrl = url.replace("http://", "https://")
        }
        if (!newUrl.startsWith("https://") && newUrl.startsWith("www.")) {
            newUrl = "https://$newUrl"
        }
        return newUrl
    }

    private fun showAlert(url: String) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.Access_Websites_Warning_Title)
            .setMessage(R.string.Access_Websites_Warning)
            .setPositiveButton(R.string.Access_Websites_Warning_Proceed) { _, _ ->
                if (url.isNotEmpty()) {
                    initWeb3Bridge(url)
                }
                webView.loadUrl(checkUrl(url))
                saveHistory(checkUrl(url))
                hideHistory()
            }
            .setNegativeButton(R.string.Alert_fallback_Cancel, null)
            .show()
    }

    private fun addWebView() {
        val layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        webView = WebView(requireActivity().applicationContext)
        binding.webRootView.addView(webView, layoutParams)
        // clear webview cache once
        val prefs = requireActivity().applicationContext
            .getSharedPreferences("dapp_webview", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("isClearCache", false)) {
            prefs.edit().putBoolean("isClearCache", true).apply()
            webView.clearCache(true)
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        setting()
    }

    private fun initWeb3Bridge(url: String) {
        web3Bridge = DAppWeb3Bridge(
            url = url,
            onRequestAccounts = {
                // Try to get accounts from active wallet
                try {
                    val account = App.accountManager.activeAccount ?: return@DAppWeb3Bridge null
                    val bridge = web3Bridge ?: return@DAppWeb3Bridge null
                    val addr = EvmKitAccess.getReceiveAddressHex(account, bridge.defaultBlockchainType)
                    if (addr != null) {
                        "[${"\""}${addr}${"\""}]"
                    } else null
                } catch (e: Exception) {
                    Log.e("Web3Bridge", "onRequestAccounts error: ${e.message}")
                    null
                }
            },
            onSendTransaction = { requestId, txObj ->
                Log.d("Web3Bridge", "onSendTransaction: id=$requestId, tx=$txObj")
                val bridge = web3Bridge ?: return@DAppWeb3Bridge

                try {
                    val paramsStr = JSONArray().apply { put(txObj) }.toString()

                    activity?.runOnUiThread {
                        WCDelegate.dappRequestEvent = WCDelegate.DAppRequest(
                            id = requestId.toLong(),
                            method = "eth_sendTransaction",
                            params = paramsStr,
                            chainId = "eip155:${bridge.defaultChain.id}",
                            peerName = url,
                            peerUrl = url,
                            peerIcon = "",
                            blockchainType = bridge.defaultBlockchainType,
                            chainName = bridge.defaultChain.name,
                            onRespond = { id, result -> bridge.resolveRequest(id.toInt(), result) },
                            onReject = { id -> bridge.rejectRequest(id.toInt()) },
                        )

                        try {
                            findNavController().slideFromBottom(R.id.wcRequestFragment)
                        } catch (e: Exception) {
                            Log.e("Web3Bridge", "slideFromBottom error: ${e.message}")
                            bridge.rejectRequest(requestId, e.message ?: "Navigation error")
                        }
                    }
                } catch (e: Exception) {
                    Log.e("Web3Bridge", "onSendTransaction error: ${e.message}")
                    bridge.rejectRequest(requestId, e.message ?: "Internal error")
                }
            },
            onSign = { requestId, method, params ->
                Log.d("Web3Bridge", "onSign: id=$requestId, method=$method")
                val bridge = web3Bridge ?: return@DAppWeb3Bridge

                try {
                    // Get active address for forming proper params
                    val account = App.accountManager.activeAccount
                    val address = account?.let {
                        EvmKitAccess.getReceiveAddressHex(it, bridge.defaultBlockchainType)
                    } ?: "0x0"

                    // Build params JSON array string matching WC format
                    val paramsStr = when (method) {
                        "personal_sign" -> JSONArray().apply { put(params); put(address) }.toString()
                        "eth_sign" -> JSONArray().apply { put(address); put(params) }.toString()
                        "eth_signTypedData", "eth_signTypedData_v4" -> JSONArray().apply { put(address); put(params) }.toString()
                        else -> JSONArray().apply { put(params) }.toString()
                    }

                    activity?.runOnUiThread {
                        WCDelegate.dappRequestEvent = WCDelegate.DAppRequest(
                            id = requestId.toLong(),
                            method = method,
                            params = paramsStr,
                            chainId = "eip155:${bridge.defaultChain.id}",
                            peerName = url,
                            peerUrl = url,
                            peerIcon = "",
                            blockchainType = bridge.defaultBlockchainType,
                            chainName = bridge.defaultChain.name,
                            onRespond = { id, result -> bridge.resolveRequest(id.toInt(), result) },
                            onReject = { id -> bridge.rejectRequest(id.toInt()) },
                        )

                        try {
                            findNavController().slideFromBottom(R.id.wcRequestFragment)
                        } catch (e: Exception) {
                            Log.e("Web3Bridge", "slideFromBottom error: ${e.message}")
                            bridge.rejectRequest(requestId, e.message ?: "Navigation error")
                        }
                    }
                } catch (e: Exception) {
                    Log.e("Web3Bridge", "onSign error: ${e.message}")
                    bridge.rejectRequest(requestId, e.message ?: "Internal error")
                }
            },
            onSwitchChain = { chainId ->
                Log.d("Web3Bridge", "onSwitchChain: $chainId")
                val requestedChain = io.horizontalsystems.ethereumkit.models.Chain.values()
                    .firstOrNull { it.id == chainId }
                requestedChain != null
            }
        )
        initSolanaBridge(url)
        Log.d("Web3Bridge", "Bridge initialized for $url")
    }

    private fun initSolanaBridge(url: String) {
        solanaBridge = DAppSolanaBridge(
            onConnect = {
                val bridge = solanaBridge
                val address = bridge?.resolveWalletAddress()
                if (address != null) bridge.setPublicKey(address)
                address
            },
            onConnected = { pubkey ->
                Log.i("SolanaBridge", "Solana connected pubkey=$pubkey — detach EVM provider in-page")
                activity?.runOnUiThread {
                    // Do NOT delete WalletConnect sessions here: that leaves Pancake with no
                    // connector at all ("Connect Wallet"). AppKit binds Solana via Wallet
                    // Standard (Phantom); only clear the injected EVM selectedAddress.
                    softDetachEvmForSolana()
                    if (::webView.isInitialized) {
                        webView.evaluateJavascript(
                            """
                            try{
                              window.__safeWalletDetachEvm&&window.__safeWalletDetachEvm();
                              window.__safeWalletNotifyStandard&&window.__safeWalletNotifyStandard();
                              window.__safeWalletReregisterStandard&&window.__safeWalletReregisterStandard();
                            }catch(e){}
                            """.trimIndent(),
                            null
                        )
                    }
                }
            },
            onSignRequest = { requestId, method, paramsJson ->
                val bridge = solanaBridge ?: return@DAppSolanaBridge
                activity?.runOnUiThread {
                    openSolanaDAppRequest(url, requestId, method, paramsJson, bridge)
                }
            }
        )
    }

    /**
     * Clear injected EVM account state so AppKit does not keep showing the WC/EVM connector
     * while the UI network is Solana. Keep WC sessions intact so switching back to BSC still works.
     */
    private fun softDetachEvmForSolana() {
        if (detachedWcForSolana) return
        detachedWcForSolana = true
        try {
            web3Bridge?.setAccounts(emptyList())
            Log.d("SolanaBridge", "soft-detached EVM accounts for Solana (WC sessions kept)")
        } catch (e: Exception) {
            Log.e("SolanaBridge", "softDetachEvmForSolana error", e)
            detachedWcForSolana = false
        }
    }

    private fun openSolanaDAppRequest(
        url: String,
        requestId: Int,
        method: String,
        paramsJson: String,
        bridge: DAppSolanaBridge,
    ) {
        try {
            WCDelegate.dappRequestEvent = WCDelegate.DAppRequest(
                id = requestId.toLong(),
                method = method,
                params = paramsJson,
                chainId = DAppSolanaBridge.CHAIN_ID,
                peerName = url,
                peerUrl = url,
                peerIcon = "",
                blockchainType = BlockchainType.Solana,
                chainName = "Solana",
                onRespond = { id, result -> bridge.resolveRequest(id.toInt(), result) },
                onReject = { id -> bridge.rejectRequest(id.toInt()) },
            )
            // Solana confirm UI (WcRequestPreScreen) reads sessionRequestEvent + WCHandlerSolana.
            WCDelegate.sessionRequestEvent = HSDAppRequest(
                topic = WCDelegate.DAPP_BRIDGE_TOPIC,
                chainId = DAppSolanaBridge.CHAIN_ID,
                method = method,
                requestId = requestId.toLong(),
                params = paramsJson,
                peerMetaData = HSDAppAppMetaData(
                    name = url,
                    description = "",
                    url = url,
                    icons = emptyList(),
                ),
            )
            findNavController().slideFromBottom(R.id.wcRequestFragment)
        } catch (e: Exception) {
            Log.e("SolanaBridge", "openSolanaDAppRequest error: ${e.message}", e)
            bridge.rejectRequest(requestId, e.message ?: "Navigation error")
        }
    }

    private fun injectWeb3Provider() {
        if (isProviderInjected) return
        isProviderInjected = true  // set immediately to prevent duplicate injection from multiple onPageFinished calls
        val bridge = web3Bridge ?: return

        // Re-register the JS bridge interface on every page load.
        // On some devices (especially Huawei with custom WebView), addJavascriptInterface
        // called before loadUrl may not persist into the loaded page's JS context.
        webView.removeJavascriptInterface("_safeWalletBridge")
        webView.addJavascriptInterface(bridge, "_safeWalletBridge")
        Log.d("Web3Bridge", "addJavascriptInterface re-registered for _safeWalletBridge")

        // Set up response callback - pushes results back to JS
        bridge.setResponseCallback { jsonResponse ->
            Log.d("Web3Bridge", "sendResponse: $jsonResponse")
            webView.post {
                val escaped = jsonResponse.replace("\\", "\\\\")
                    .replace("'", "\\'")
                    .replace("\n", "\\n")
                    .replace("\r", "")
                webView.evaluateJavascript(
                    "window._safeWalletOnResponse && window._safeWalletOnResponse('$escaped');",
                    { evalResult -> Log.d("Web3Bridge", "Response JS evaluated: $evalResult") }
                )
            }
        }

        // Pre-set account info BEFORE injecting script to avoid race condition.
        // The script uses these synchronized values for chainId/networkVersion/selectedAddress.
        val chainIdHex = "0x" + bridge.defaultChain.id.toString(16)
        val networkVersion = bridge.defaultChain.id.toString()
        var selectedAddress = ""

        try {
            val account = App.accountManager.activeAccount
            if (account != null) {
                val addr = EvmKitAccess.getReceiveAddressHex(account, bridge.defaultBlockchainType)
                if (addr != null) {
                    bridge.setAccounts(listOf(addr))
                    selectedAddress = addr
                }
            }
        } catch (e: Exception) {
            Log.e("Web3Bridge", "setAccounts error: ${e.message}")
        }

        // Inject the provider script with synchronized state
        val script = bridge.buildProviderScript(chainIdHex, networkVersion, selectedAddress)
        webView.evaluateJavascript(script) { injectResult ->
            // injectResult is null for IIFE (no explicit return), which is normal
            Log.d("Web3Bridge", "Provider evaluated: $injectResult (null is expected for IIFE)")

            // Verify that window.ethereum was actually set up
            webView.evaluateJavascript("window.ethereum && window.ethereum._safeWalletInjected") { hasProvider ->
                val success = "true" == hasProvider
                Log.d("Web3Bridge", "Provider verified: _safeWalletInjected=$hasProvider, success=$success, chainId=$chainIdHex, networkVersion=$networkVersion, address=$selectedAddress")
                if (!success) {
                    Log.e("Web3Bridge", "Provider injection failed! window.ethereum._safeWalletInjected not set")
                    isProviderInjected = false  // allow retry on next onPageFinished
                }
            }
        }
    }

    private var retryCount = 0
    private var lastFailedUrl: String? = null
    @SuppressLint("SetJavaScriptEnabled")
    private fun setting() {
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                Log.e("connectWallet", "shouldOverrideUrlLoading: $url")
                if (url?.contains("requestId") == true || url?.startsWith("data:text/html") == true) return true
                if (url?.contains("/wc?uri=") == true) {
                    val connectLink = url.substring(url.indexOf("wc?uri=") + 7)
                    val decode = URLDecoder.decode(connectLink)
                    Log.d("connectWallet", "shouldOverrideUrlLoading: ${decode}")
                    try { connectWallet(decode) } catch (e: Exception) { Log.e("connectWallet", "connectWallet error: ${e.message}", e) }
                    return true
                }
                if (url?.startsWith("wc:") == true) {
                    try { connectWallet(url) } catch (e: Exception) { Log.e("connectWallet", "connectWallet error: ${e.message}", e) }
                    return true
                }
                url?.let {
                    view?.loadUrl(url)
                    // Re-inject on navigation and keep urlString in sync
                    urlString = url
                    isProviderInjected = false
                    // Re-enable auto-connect for the new page
                    autoConnect = true
                }
                return false
            }

            /**
             * Intercept main page response to strip CSP headers.
             * Uniswap's CSP blocks privy.app.uniswap.org iframe which is needed for wallet connection.
             */
            @Suppress("DEPRECATION")
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (request == null || !request.isForMainFrame) return null
                val url = request.url?.toString() ?: return null
                if (!url.contains("app.uniswap.org")) return null

                try {
                    val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    connection.setRequestProperty("User-Agent", request.requestHeaders?.get("User-Agent") ?: "Mozilla/5.0")
                    // Forward cookies from WebView
                    val cookies = CookieManager.getInstance().getCookie(url)
                    if (!cookies.isNullOrEmpty()) {
                        connection.setRequestProperty("Cookie", cookies)
                    }
                    connection.connect()

                    val contentType = connection.contentType ?: "text/html; charset=utf-8"
                    val mimeType = contentType.split(";")[0].trim()
                    val encoding = connection.contentEncoding ?: "utf-8"
                    var body = connection.inputStream.use { it.readBytes() }

                    // Sync cookies back to WebView
                    connection.headerFields?.get("Set-Cookie")?.forEach { cookie ->
                        CookieManager.getInstance().setCookie(url, cookie)
                    }

                    // Strip CSP from both HTTP headers and HTML <meta> tags to allow privy iframe
                    val headers = mutableMapOf<String, String>()
                    connection.headerFields?.forEach { (key, values) ->
                        if (key != null && values != null && values.isNotEmpty()) {
                            if (!key.equals("Content-Security-Policy", ignoreCase = true) &&
                                !key.equals("Content-Security-Policy-Report-Only", ignoreCase = true)) {
                                headers[key] = values.joinToString(", ")
                            }
                        }
                    }

                    // Also strip <meta> CSP tags from HTML body (Uniswap may set CSP via meta tags)
                    if (mimeType.contains("html", ignoreCase = true)) {
                        val bodyStr = String(body, charset(encoding))
                        val stripped = bodyStr
                            .replace(Regex("<meta\\s+http-equiv\\s*=\\s*[\"']Content-Security-Policy[\"'][^>]*>", RegexOption.IGNORE_CASE), "")
                            .replace(Regex("<meta\\s+http-equiv\\s*=\\s*[\"']Content-Security-Policy-Report-Only[\"'][^>]*>", RegexOption.IGNORE_CASE), "")
                        body = stripped.toByteArray(charset(encoding))
                    }

                    Log.d("Web3Bridge", "CSP stripped for: $url")
                    return WebResourceResponse(mimeType, encoding,
                        connection.responseCode, connection.responseMessage, headers, body.inputStream())
                } catch (e: Exception) {
                    Log.e("Web3Bridge", "CSP strip error: ${e.message}")
                }
                return null
            }

            @Suppress("DEPRECATION")
            override fun shouldInterceptRequest(view: WebView?, url: String?): WebResourceResponse? {
                return null
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                Log.d("connectWallet", "onReceivedSslError= $error")
                handler?.proceed()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                Log.d("connectWallet", "onReceivedError error=${error?.errorCode}, ${error?.description}")
                // 只处理主框架的错误，不处理 iframe 等子资源
                if (request?.isForMainFrame == true) {
                    val errorCode = error?.errorCode
                    val url = request.url.toString()

                    if (isRetryableError(errorCode)) {
                        retryCount++
                        lastFailedUrl = url

                        Log.d("WebView", "加载失败，第${retryCount}次重试: $url")

                        // 重置 autoConnect 以便下次页面加载完成后重新执行 getSession
                        autoConnect = true

                        // 延迟后重试
                        view?.postDelayed({
                            view.loadUrl(url)
                        }, 2000)
                    } else {
                        // 非可重试错误，显示错误页面
                        retryCount = 0
                        showErrorPage(view, errorCode ?: -1)
                    }
                } else {
//                    super.onReceivedError(view, request, error)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                errorCode: Int,
                description: String?,
                failingUrl: String?
            ) {

            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                // New document wipes injected JS; allow re-injection on onPageFinished.
                isProviderInjected = false
                isSolanaProviderInjected = false
                detachedWcForSolana = false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                // 页面加载成功，重置重试计数和连接状态
                retryCount = 0
                lastFailedUrl = null
                isConnecting = false
                // Update urlString to keep it in sync (handles redirects, user input navigation)
                if (url != null && url.isNotEmpty() && url != "about:blank") {
                    urlString = url
                }
                // Inject Web3 + Solana providers
                injectWeb3Provider()
                injectSolanaProvider()
                // Fallback auto-connect: onProgressChanged(100) may fire before urlString is set,
                // so retry getSession() here now that urlString should be available.
                if (autoConnect && urlString.isNotEmpty()) {
                    autoConnect = false
                    getSession()
                }
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                Log.e("connectWallet", "progress: $newProgress")
                binding.progressBar.progress = newProgress
                super.onProgressChanged(view, newProgress)
                if (newProgress == 100 && autoConnect && urlString.isNotEmpty()) {
                    autoConnect = false
                    getSession()
                }
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?
            ): Boolean {
                // Intercept _bridge: prefixed prompts as a JS-to-native communication channel.
                // This is a fallback for when addJavascriptInterface does not work (e.g. Huawei devices).
                if (message != null && message.startsWith("_bridge:")) {
                    val jsonMessage = message.substring(8)
                    val response = web3Bridge?.postMessage(jsonMessage) ?: ""
                    result?.confirm(response)
                    return true
                }
                if (message != null && message.startsWith("_solanaBridge:")) {
                    val jsonMessage = message.substring("_solanaBridge:".length)
                    val response = solanaBridge?.postMessage(jsonMessage) ?: ""
                    result?.confirm(response)
                    return true
                }
                return super.onJsPrompt(view, url, message, defaultValue, result)
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    Log.e("Web3JS", "${consoleMessage?.message()} -- line ${consoleMessage?.lineNumber()} of ${consoleMessage?.sourceId()}")
                } else {
                    Log.d("Web3JS", "[${consoleMessage?.messageLevel()}] ${consoleMessage?.message()}")
                }
                return true
            }
        }
        val webViewSettings = webView.settings
        webViewSettings.javaScriptEnabled = true
        webViewSettings.domStorageEnabled = true
        webViewSettings.loadWithOverviewMode = true
        webViewSettings.domStorageEnabled = true
        webViewSettings.databaseEnabled = true
        webViewSettings.loadWithOverviewMode = true
        webViewSettings.useWideViewPort = true
        webViewSettings.allowFileAccess = true
        webViewSettings.allowContentAccess = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            webViewSettings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }

        // Register Web3 + Solana bridges as JS interfaces
        web3Bridge?.let { bridge ->
            webView.addJavascriptInterface(bridge, "_safeWalletBridge")
        }
        solanaBridge?.let { bridge ->
            webView.addJavascriptInterface(bridge, "_safeWalletSolanaBridge")
        }
    }

    private fun injectSolanaProvider() {
        if (isSolanaProviderInjected) return
        isSolanaProviderInjected = true
        val bridge = solanaBridge ?: return

        webView.removeJavascriptInterface("_safeWalletSolanaBridge")
        webView.addJavascriptInterface(bridge, "_safeWalletSolanaBridge")

        bridge.setResponseCallback { jsonResponse ->
            webView.post {
                val escaped = jsonResponse.replace("\\", "\\\\")
                    .replace("'", "\\'")
                    .replace("\n", "\\n")
                    .replace("\r", "")
                webView.evaluateJavascript(
                    "window._safeWalletSolanaOnResponse && window._safeWalletSolanaOnResponse('$escaped');",
                    null
                )
            }
        }

        var selectedPubkey = ""
        try {
            val addr = bridge.resolveWalletAddress()
            if (!addr.isNullOrBlank()) {
                bridge.setPublicKey(addr)
                selectedPubkey = addr
            }
        } catch (e: Exception) {
            Log.e("SolanaBridge", "setPublicKey error: ${e.message}")
        }

        val script = bridge.buildProviderScript(selectedPubkey)
        webView.evaluateJavascript(script) { injectResult ->
            Log.d("SolanaBridge", "Provider evaluated: $injectResult")
            webView.evaluateJavascript("window.solana && window.solana._safeWalletSolanaInjected") { hasProvider ->
                val success = "true" == hasProvider
                Log.d("SolanaBridge", "Provider verified: $hasProvider success=$success pubkey=$selectedPubkey")
                if (!success) {
                    isSolanaProviderInjected = false
                } else if (selectedPubkey.isNotEmpty()) {
                    // Staggered promote covers slow AppKit hydrate on second DApp open.
                    webView.postDelayed({ promoteSolanaConnection(force = true) }, 800)
                    webView.postDelayed({ promoteSolanaConnection(force = true) }, 2500)
                    webView.postDelayed({ promoteSolanaConnection(force = true) }, 5000)
                    webView.postDelayed({ promoteSolanaConnection(force = true) }, 8000)
                }
            }
        }
    }

    /**
     * After EVM WalletConnect drops (or on Solana inject / second open), ask the page
     * to connect via window.solana / Wallet Standard and auto-pick Phantom on Solana UI.
     */
    private fun promoteSolanaConnection(force: Boolean = false) {
        if (!::webView.isInitialized) return
        webView.post {
            val js = if (force) {
                """
                (function(){
                  try {
                    if (typeof window.__safeWalletForceAutoConnect === 'function') {
                      window.__safeWalletForceAutoConnect('native');
                    } else if (typeof window.__safeWalletPromoteSolana === 'function') {
                      window.__safeWalletPromoteSolana(true);
                    } else if (window.solana && window.solana.connect) {
                      window.solana.connect({});
                    }
                  } catch (e) { console.warn('SafeWallet promoteSolana', e); }
                })();
                """.trimIndent()
            } else {
                """
                (function(){
                  try {
                    if (typeof window.__safeWalletPromoteSolana === 'function') {
                      window.__safeWalletPromoteSolana();
                    } else if (window.solana && window.solana.connect) {
                      window.solana.connect({});
                    }
                  } catch (e) { console.warn('SafeWallet promoteSolana', e); }
                })();
                """.trimIndent()
            }
            webView.evaluateJavascript(js, null)
        }
    }

    private fun isRetryableError(errorCode: Int?): Boolean {
        return errorCode == ERROR_TIMEOUT ||           // ERR_CONNECTION_TIMED_OUT
                errorCode == ERROR_CONNECT ||           // 连接失败
                errorCode == ERROR_HOST_LOOKUP ||       // DNS 解析失败
                errorCode == ERROR_PROXY_AUTHENTICATION // 代理认证
    }

    private fun showErrorPage(view: WebView?, errorCode: Int) {
        val html = """
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <style>
                body {
                    text-align: center;
                    padding: 50px;
                    font-family: system-ui, -apple-system, sans-serif;
                }
                h2 {
                    font-size: 48px;
                    margin-bottom: 20px;
                }
                p {
                    font-size: 32px;
                    margin-bottom: 40px;
                    color: #666;
                }
                button {
                    font-size: 36px;
                    padding: 16px 48px;
                    background-color: #007aff;
                    color: white;
                    border: none;
                    border-radius: 12px;
                    cursor: pointer;
                }
                button:active {
                    background-color: #0051d5;
                }
                #retryHint {
                    font-size: 28px;
                    color: #999;
                    margin-top: 30px;
                }
            </style>
        </head>
        <body>
            <h2>加载失败</h2>
            <p>错误码: $errorCode</p>
            <button onclick="location.reload()">点击重试</button>
            <div id="retryHint">3 秒后自动重试...</div>
            <script>
                var countdown = 3;
                var el = document.getElementById('retryHint');
                var timer = setInterval(function() {
                    countdown--;
                    if (countdown <= 0) {
                        clearInterval(timer);
                        location.reload();
                    } else {
                        el.textContent = countdown + ' 秒后自动重试...';
                    }
                }, 1000);
            </script>
        </body>
        </html>
    """.trimIndent()
        view?.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)

        // Also schedule a native-level retry after 4 seconds as fallback
        view?.postDelayed({
            autoConnect = true
            view.loadUrl(lastFailedUrl ?: urlString)
        }, 4000)
    }

    private fun getSession() {
        Log.e("connectWallet", "getSession() called, urlString='$urlString', autoConnect=$autoConnect")
        if (urlString.isEmpty()) {
            Log.e("connectWallet", "getSession: urlString is empty, skipping")
            return
        }
        val account = App.accountManager.activeAccount
        if (account == null) {
            Log.e("connectWallet", "getSession: no active account, skipping")
            return
        }
        val accountId = account.id
        Log.e("connectWallet", "auto connect for $urlString")

        // Find existing WC v2 sessions that match this dapp URL.
        // WCSessionManager maintains active sessions connected via the relay server.
        // If a matching session exists, the dapp can immediately use it for requests.
        val sessions = App.wcSessionManager.sessions
        for (session in sessions) {
            val peerUrl = session.metaData?.url ?: continue
            Log.e("connectWallet", "checking session: topic=${session.topic}, peerUrl=$peerUrl")

            // Match by comparing the dapp URL with the session's peer URL.
            // Use contains to handle URL scheme differences (http vs https).
            if (peerUrl.contains(urlString, ignoreCase = true) ||
                urlString.contains(peerUrl, ignoreCase = true)) {
                Log.e("connectWallet", "auto connect success: matched session topic=${session.topic}, peer=${session.metaData?.name}")
                return
            }
        }

        Log.e("connectWallet", "auto connect: no matching WC session found for $urlString")
    }

    private fun getKey(linkString: String): String {
        return Base64.encodeToString(linkString.toByteArray(), Base64.DEFAULT)
    }

    private fun connectWallet(connectionLink: String) {
        if (connectionLink.endsWith("@1") || connectionLink.endsWith("@2")) return
        if (isConnecting) return
        isConnecting = true
        when {
            connectionLink.contains("@1?") -> {}
            connectionLink.contains("@2?") -> wc2Connect(null, connectionLink)
        }
    }

    private fun connectSession(session: String, isV1: Boolean) {
        if (isConnecting) return
        isConnecting = true
        if (isV1) {

        } else {
            wc2Connect(session, null)
        }
    }

    private fun wc2Connect(topic: String?, connectionLink: String?) {
        walletConnectListViewModel.setConnectionUri(connectionLink ?: "")
    }

    override fun onDestroy() {
//        viewModel.cancel()
        webView?.let {
            (webView.parent as ViewGroup).removeView(webView)
            it.destroy()
        }
        disposables.dispose()
        MainModule.isOpenDapp = false
        super.onDestroy()
    }

    private fun initHistoryView() {
        val historyList = getHistory()
        if (historyList.isEmpty()) {
            hideHistory()
            return
        }
        adapter = DAppHistoryAdapter(historyList, object : DAppHistoryAdapter.HistoryClickListener {
            override fun onClick(url: String) {
                hideHistory()
                binding.inputWebUrl.setText(url)
                if (!isShowWarning) {
                    isShowWarning = true
                    showAlert(url)
                } else {
                    webView.loadUrl(checkUrl(url))
                }
            }
        })
        binding.rvHistory.adapter = adapter
        binding.ivDelete.setOnClickListener {
            deleteHistory()
        }
    }

    private fun getHistory(): List<String> {
        val sp = App.preferences
        val historyList = sp.getStringSet(HISTORY_KEY, mutableSetOf())
        return historyList?.map {
            it
        } ?: emptyList()
    }

    private fun saveHistory(url: String) {
        val sp = App.preferences
        val historyList = sp.getStringSet(HISTORY_KEY, mutableSetOf())
        historyList?.let {
            historyList.add(url)
            sp.edit().putStringSet(HISTORY_KEY, historyList).commit()
        }
    }

    private fun deleteHistory() {
        App.preferences.edit().remove(HISTORY_KEY).commit()
        adapter?.updateData(emptyList())
        hideHistory()
    }

    private fun hideHistory() {
        binding.layoutHistory.visibility = View.GONE
    }

    @Parcelize
    data class Input(
            val url: String,
            val name: String,
            val isInput: Boolean? = false
    ) : Parcelable
}
