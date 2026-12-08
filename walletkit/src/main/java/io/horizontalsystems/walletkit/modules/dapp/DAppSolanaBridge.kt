package io.horizontalsystems.walletkit.modules.dapp

import android.util.Log
import android.webkit.JavascriptInterface
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.SolanaKitAccess
import io.horizontalsystems.walletkit.entities.AccountType
import org.json.JSONArray
import org.json.JSONObject

/**
 * Native-JS bridge that injects a Phantom-compatible [window.solana] into the DApp WebView.
 *
 * PancakeSwap and similar multi-chain dApps leave WalletConnect (eip155) when the user picks
 * Solana; they then look for an injected Solana provider. Without this bridge the site drops
 * the connection because Solana is not driven by ethereum WC methods.
 */
class DAppSolanaBridge(
    private val onConnect: () -> String?,
    /** Fired after a successful Solana connect so the host can drop EVM WalletConnect. */
    private val onConnected: (String) -> Unit = {},
    /** (requestId, method, paramsJsonObjectString) - opens confirm UI */
    private val onSignRequest: (Int, String, String) -> Unit,
) {
    companion object {
        private const val TAG = "DAppSolanaBridge"
        const val CHAIN_ID = "solana:5eykt4UsFv8P8NJdTREpY1vzqKqZKvdp"
    }

    @Volatile
    private var connectedPubkey: String? = null

    @Volatile
    private var responseCallback: ((String) -> Unit)? = null

    private val pendingRequests = mutableSetOf<Int>()

    fun setResponseCallback(callback: (String) -> Unit) {
        responseCallback = callback
    }

    fun setPublicKey(pubkey: String?) {
        connectedPubkey = pubkey
    }

    fun getPublicKey(): String? = connectedPubkey ?: resolveAddress()

    /** Resolve Solana receive address for the active account (does not mark connected). */
    fun resolveWalletAddress(): String? = resolveAddress()

    fun resolveRequest(id: Int, resultJson: String) {
        pendingRequests.remove(id)
        // resultJson is already a JSON value (object/string); wrap as RPC result
        sendRawResponse(id, resultJson, null)
    }

    fun rejectRequest(id: Int, message: String = "Rejected by user") {
        pendingRequests.remove(id)
        sendRawResponse(id, null, mapOf("code" to 4001, "message" to message))
    }

    @JavascriptInterface
    fun postMessage(jsonMessage: String): String {
        Log.d(TAG, "postMessage: $jsonMessage")
        return try {
            val msg = JSONObject(jsonMessage)
            val id = msg.getInt("id")
            val method = msg.getString("method")
            val params = msg.optJSONObject("params")
                ?: (msg.optJSONArray("params")?.optJSONObject(0))
                ?: JSONObject()

            when (method) {
                "connect", "getPublicKey" -> {
                    val pubkey = ensureConnected()
                    if (pubkey == null) {
                        Log.w(TAG, "connect failed: no Solana address for active account")
                        buildJsonRpcResponse(
                            id,
                            null,
                            mapOf("code" to 4001, "message" to "No Solana wallet")
                        )
                    } else {
                        Log.i(TAG, "connect ok pubkey=$pubkey method=$method")
                        if (method == "connect") {
                            try {
                                onConnected(pubkey)
                            } catch (e: Exception) {
                                Log.e(TAG, "onConnected callback error", e)
                            }
                        }
                        buildJsonRpcResponse(id, JSONObject().put("publicKey", pubkey), null)
                    }
                }

                "disconnect" -> {
                    connectedPubkey = null
                    buildJsonRpcResponse(id, true, null)
                }

                "isConnected" -> {
                    buildJsonRpcResponse(id, !getPublicKey().isNullOrBlank(), null)
                }

                "signTransaction",
                "signAllTransactions",
                "signMessage",
                "signAndSendTransaction" -> {
                    pendingRequests.add(id)
                    val wcMethod = when (method) {
                        "signTransaction" -> "solana_signTransaction"
                        "signAllTransactions" -> "solana_signAllTransactions"
                        "signMessage" -> "solana_signMessage"
                        else -> "solana_signAndSendTransaction"
                    }
                    // Normalize params to the WC Solana JSON shape expected by WCHandlerSolana.
                    val wcParams = normalizeParams(wcMethod, params)
                    onSignRequest(id, wcMethod, wcParams)
                    ""
                }

                else -> buildJsonRpcResponse(
                    id,
                    null,
                    mapOf("code" to -32601, "message" to "Method not found: $method")
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "postMessage error", e)
            try {
                val id = JSONObject(jsonMessage).optInt("id", -1)
                if (id >= 0) {
                    buildJsonRpcResponse(
                        id,
                        null,
                        mapOf("code" to -32603, "message" to (e.message ?: "Internal error"))
                    )
                } else ""
            } catch (_: Exception) {
                ""
            }
        }
    }

    private fun ensureConnected(): String? {
        connectedPubkey?.let { return it }
        val pubkey = onConnect() ?: resolveAddress()
        connectedPubkey = pubkey
        return pubkey
    }

    private fun resolveAddress(): String? {
        val account = App.accountManager.activeAccount ?: return null
        if (account.type !is AccountType.Mnemonic && account.type !is AccountType.SolanaAddress) {
            return null
        }
        // Prefer deriving from seed/account so connect works even if SOL is not enabled
        // in the balance list (activeWallets may not contain a Solana wallet).
        SolanaKitAccess.getAddress(account)?.let { return it }

        return App.walletManager.activeWallets
            .firstOrNull { it.token.blockchainType == BlockchainType.Solana }
            ?.let { wallet ->
                App.adapterManager.getReceiveAdapterForWallet(wallet)?.receiveAddress
            }
    }

    private fun normalizeParams(wcMethod: String, params: JSONObject): String {
        return when (wcMethod) {
            "solana_signTransaction" -> {
                val tx = params.optString("transaction")
                    .ifBlank { params.optString("message") }
                JSONObject().put("transaction", tx).toString()
            }

            "solana_signAllTransactions" -> {
                val arr = params.optJSONArray("transactions") ?: JSONArray()
                JSONObject().put("transactions", arr).toString()
            }

            "solana_signMessage" -> {
                val message = params.optString("message")
                val pubkey = params.optString("pubkey").ifBlank { getPublicKey().orEmpty() }
                JSONObject()
                    .put("message", message)
                    .put("pubkey", pubkey)
                    .toString()
            }

            else -> {
                val tx = params.optString("transaction")
                    .ifBlank { params.optString("message") }
                JSONObject().put("transaction", tx).toString()
            }
        }
    }

    private fun sendRawResponse(id: Int, resultJson: String?, error: Map<String, Any>?) {
        val msg = JSONObject()
        msg.put("jsonrpc", "2.0")
        msg.put("id", id)
        if (error != null) {
            msg.put("error", JSONObject(error))
        } else if (resultJson == null) {
            msg.put("result", JSONObject.NULL)
        } else {
            // Prefer embedding parsed JSON so JS gets objects, not escaped strings.
            val trimmed = resultJson.trim()
            msg.put(
                "result",
                when {
                    trimmed.startsWith("{") -> JSONObject(trimmed)
                    trimmed.startsWith("[") -> JSONArray(trimmed)
                    trimmed == "true" || trimmed == "false" -> trimmed.toBoolean()
                    else -> resultJson
                }
            )
        }
        responseCallback?.invoke(msg.toString())
    }

    private fun buildJsonRpcResponse(id: Int, result: Any?, error: Map<String, Any>?): String {
        val msg = JSONObject()
        msg.put("jsonrpc", "2.0")
        msg.put("id", id)
        if (error != null) {
            msg.put("error", JSONObject(error))
        } else {
            msg.put("result", result ?: JSONObject.NULL)
        }
        return msg.toString()
    }

    fun buildProviderScript(selectedPubkey: String): String {
        val hasKey = selectedPubkey.isNotEmpty()
        val pubkeyJs = if (hasKey) JSONObject.quote(selectedPubkey) else "null"
        return """
(function() {
    var syncedPubkey = $pubkeyJs;

    // Second open / SPA re-inject: provider already exists — still force AppKit auto-connect.
    if (window.solana && window.solana._safeWalletSolanaInjected) {
        try {
            if (syncedPubkey) {
                window.solana.isConnected = true;
                if (!window.solana.publicKey || window.solana.publicKey.toString() !== syncedPubkey) {
                    // publicKey helper may already exist on the live provider
                    if (typeof window.solana.connect === 'function') {
                        window.solana.connect({}).catch(function(){});
                    }
                }
            }
            if (typeof window.__safeWalletForceAutoConnect === 'function') {
                window.__safeWalletForceAutoConnect('reinject');
            } else if (typeof window.__safeWalletPromoteSolana === 'function') {
                window.__safeWalletPromoteSolana();
            }
        } catch (e) { console.warn('SafeWallet reinject promote', e); }
        return;
    }

    var requestId = 0;
    var pending = {};
    var listeners = {};

    function getBridge() {
        var b = window._safeWalletSolanaBridge;
        return (b && typeof b.postMessage === 'function') ? b : null;
    }

    function nativePost(msg) {
        var b = getBridge();
        if (b) return b.postMessage(msg);
        var result = prompt('_solanaBridge:' + msg);
        return (result == null) ? '' : result;
    }

    function sendRequest(method, params) {
        return new Promise(function(resolve, reject) {
            var id = ++requestId;
            var payload = JSON.stringify({ id: id, method: method, params: params || {} });
            var sync = nativePost(payload);
            if (sync) {
                try {
                    var resp = JSON.parse(sync);
                    if (resp.error) reject(Object.assign(new Error(resp.error.message || 'RPC Error'), { code: resp.error.code }));
                    else resolve(resp.result);
                } catch (e) { reject(e); }
            } else {
                pending[id] = { resolve: resolve, reject: reject };
            }
        });
    }

    function emit(event, data) {
        (listeners[event] || []).forEach(function(fn) {
            try { fn(data); } catch (e) { console.error('SafeWallet solana emit', e); }
        });
    }

    function makePublicKey(base58) {
        if (!base58) return null;
        // Wallet Adapter does: new PublicKey(wallet.publicKey.toBytes())
        var bytes = null;
        try { bytes = base58ToBytes(base58); } catch (e) { bytes = null; }
        return {
            toString: function() { return base58; },
            toBase58: function() { return base58; },
            toJSON: function() { return base58; },
            toBytes: function() { return bytes ? new Uint8Array(bytes) : new Uint8Array(0); },
            toBuffer: function() { return bytes ? new Uint8Array(bytes) : new Uint8Array(0); }
        };
    }

    function bytesToBase64(bytes) {
        var bin = '';
        var arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
        for (var i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i]);
        return btoa(bin);
    }

    function base64ToBytes(b64) {
        var bin = atob(b64);
        var out = new Uint8Array(bin.length);
        for (var i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
        return out;
    }

    // Minimal base58 decode for pubkey/signature bytes (Phantom returns Uint8Array).
    // Declared before makePublicKey so toBytes() can use it.
    var B58 = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz';
    function base58ToBytes(str) {
        if (!str) return new Uint8Array(0);
        var bytes = [0];
        for (var i = 0; i < str.length; i++) {
            var value = B58.indexOf(str[i]);
            if (value < 0) throw new Error('Invalid base58');
            var carry = value;
            for (var j = 0; j < bytes.length; j++) {
                carry += bytes[j] * 58;
                bytes[j] = carry & 0xff;
                carry >>= 8;
            }
            while (carry > 0) {
                bytes.push(carry & 0xff);
                carry >>= 8;
            }
        }
        for (var k = 0; k < str.length && str[k] === '1'; k++) bytes.push(0);
        return new Uint8Array(bytes.reverse());
    }

    function serializeTx(transaction) {
        if (typeof transaction === 'string') return transaction;
        if (transaction && typeof transaction.serialize === 'function') {
            var bytes = transaction.serialize({ requireAllSignatures: false, verifySignatures: false });
            return bytesToBase64(bytes);
        }
        if (transaction && transaction.message && typeof transaction.serialize === 'function') {
            return bytesToBase64(transaction.serialize());
        }
        throw new Error('Unsupported Solana transaction encoding');
    }

    function applySignedTx(transaction, result) {
        if (!result) return transaction;
        try {
            if (result.transaction && transaction && transaction.constructor && transaction.constructor.from) {
                return transaction.constructor.from(base64ToBytes(result.transaction));
            }
        } catch (e) { console.warn('SafeWallet solana reconstruct tx', e); }
        try {
            if (result.signature && transaction && typeof transaction.addSignature === 'function' && window.solana.publicKey) {
                transaction.addSignature(window.solana.publicKey, base58ToBytes(result.signature));
            }
        } catch (e) { console.warn('SafeWallet solana addSignature', e); }
        return transaction;
    }

    window.solana = {
        _safeWalletSolanaInjected: true,
        isPhantom: true,
        isSafeWallet: true,
        isConnected: ${if (hasKey) "true" else "false"},
        publicKey: makePublicKey(syncedPubkey),

        connect: function(opts) {
            return sendRequest('connect', opts || {}).then(function(res) {
                var key = (res && res.publicKey) ? res.publicKey : null;
                window.solana.publicKey = makePublicKey(key);
                window.solana.isConnected = !!key;
                emit('connect', window.solana.publicKey);
                emit('accountChanged', window.solana.publicKey);
                return { publicKey: window.solana.publicKey };
            });
        },

        disconnect: function() {
            return sendRequest('disconnect', {}).then(function() {
                window.solana.publicKey = null;
                window.solana.isConnected = false;
                emit('disconnect');
                emit('accountChanged', null);
            });
        },

        signTransaction: function(transaction) {
            var encoded = serializeTx(transaction);
            return sendRequest('signTransaction', { transaction: encoded }).then(function(result) {
                return applySignedTx(transaction, result);
            });
        },

        signAllTransactions: function(transactions) {
            var encoded = (transactions || []).map(serializeTx);
            return sendRequest('signAllTransactions', { transactions: encoded }).then(function(result) {
                var signed = (result && result.transactions) ? result.transactions : [];
                return (transactions || []).map(function(tx, i) {
                    return applySignedTx(tx, { transaction: signed[i] });
                });
            });
        },

        signAndSendTransaction: function(transaction, options) {
            var encoded = serializeTx(transaction);
            return sendRequest('signAndSendTransaction', { transaction: encoded, options: options || {} }).then(function(result) {
                return { signature: (result && result.signature) ? result.signature : result };
            });
        },

        signMessage: function(message, display) {
            var encoded;
            if (typeof message === 'string') {
                encoded = message;
            } else {
                // Phantom expects Uint8Array; WC Solana bridge uses base58 message.
                var bytes = message instanceof Uint8Array ? message : new Uint8Array(message);
                // encode to base58 via a tiny encoder
                var digits = [0];
                for (var i = 0; i < bytes.length; i++) {
                    var carry = bytes[i];
                    for (var j = 0; j < digits.length; j++) {
                        carry += digits[j] << 8;
                        digits[j] = carry % 58;
                        carry = (carry / 58) | 0;
                    }
                    while (carry > 0) {
                        digits.push(carry % 58);
                        carry = (carry / 58) | 0;
                    }
                }
                for (var z = 0; z < bytes.length && bytes[z] === 0; z++) digits.push(0);
                encoded = digits.reverse().map(function(d) { return B58[d]; }).join('');
            }
            var pubkey = window.solana.publicKey ? window.solana.publicKey.toString() : '';
            return sendRequest('signMessage', { message: encoded, pubkey: pubkey, display: display || 'utf8' }).then(function(result) {
                var sig = (result && result.signature) ? result.signature : result;
                return {
                    signature: typeof sig === 'string' ? base58ToBytes(sig) : sig,
                    publicKey: window.solana.publicKey
                };
            });
        },

        request: function(args) {
            var method = args && args.method;
            var params = (args && args.params) || {};
            if (method === 'connect') return window.solana.connect(params);
            if (method === 'disconnect') return window.solana.disconnect();
            return sendRequest(method, params);
        },

        on: function(event, listener) {
            if (!listeners[event]) listeners[event] = [];
            listeners[event].push(listener);
        },
        off: function(event, listener) {
            if (!listeners[event]) return;
            listeners[event] = listeners[event].filter(function(fn) { return fn !== listener; });
        },
        removeListener: function(event, listener) { window.solana.off(event, listener); },
        emit: emit
    };

    // Pancake / Wallet Adapter detect Phantom via window.phantom.solana + isPhantomInstalled
    try {
        window.isPhantomInstalled = true;
        window.phantom = window.phantom || {};
        window.phantom.solana = window.solana;
    } catch (e) {}

    window._safeWalletSolanaOnResponse = function(jsonStr) {
        try {
            var resp = JSON.parse(jsonStr);
            var p = pending[resp.id];
            if (!p) return;
            delete pending[resp.id];
            if (resp.error) p.reject(Object.assign(new Error(resp.error.message || 'RPC Error'), { code: resp.error.code }));
            else p.resolve(resp.result);
        } catch (e) { console.error('SafeWallet solana onResponse', e); }
    };

    // Wallet Standard registration so Reown AppKit / Pancake Solana adapter finds us
    // when the user switches network from EVM (WalletConnect) to Solana.
    //
    // IMPORTANT: wallet-standard:register-wallet event.detail MUST be the callback
    // function itself (see @wallet-standard/wallet registerWallet). Passing
    // { callback: fn } makes AppKit's getWallets() call an object → TypeError →
    // Phantom never appears and Solana stays on "Connect Wallet".
    (function registerWalletStandard() {
        var SOLANA_CHAINS = ['solana:mainnet', 'solana:5eykt4UsFv8P8NJdTREpY1vzqKqZKvdp'];
        var ACCOUNT_FEATURES = [
            'solana:signTransaction',
            'solana:signAndSendTransaction',
            'solana:signMessage',
            'standard:connect',
            'standard:disconnect'
        ];

        function buildAccount() {
            if (!window.solana.publicKey) return null;
            var pk = window.solana.publicKey;
            var bytes = pk.toBytes ? pk.toBytes() : new Uint8Array(0);
            return {
                address: pk.toString(),
                publicKey: bytes,
                chains: SOLANA_CHAINS,
                features: ACCOUNT_FEATURES
            };
        }

        function accounts() {
            var a = buildAccount();
            return a ? [a] : [];
        }

        var listenersWS = [];
        function emitChange(accs) {
            listenersWS.forEach(function(l) {
                try { l({ accounts: accs }); } catch (e) {}
            });
        }

        function encodeTxInput(transaction) {
            if (!transaction) throw new Error('Missing transaction');
            if (typeof transaction === 'string') return transaction;
            if (transaction instanceof Uint8Array) return bytesToBase64(transaction);
            if (ArrayBuffer.isView(transaction)) return bytesToBase64(new Uint8Array(transaction.buffer));
            return serializeTx(transaction);
        }

        var wallet = {
            version: '1.0.0',
            name: 'Phantom',
            icon: 'data:image/svg+xml;base64,PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciIHZpZXdCb3g9IjAgMCAxMjggMTI4Ij48Y2lyY2xlIGN4PSI2NCIgY3k9IjY0IiByPSI2NCIgZmlsbD0iI0FCOUZGOSIvPjwvc3ZnPg==',
            chains: SOLANA_CHAINS,
            features: {
                'standard:connect': {
                    version: '1.0.0',
                    connect: async function(input) {
                        var opts = (input && input.silent) ? { onlyIfTrusted: true } : {};
                        await window.solana.connect(opts);
                        var acc = accounts();
                        emitChange(acc);
                        return { accounts: acc };
                    }
                },
                'standard:disconnect': {
                    version: '1.0.0',
                    disconnect: async function() {
                        await window.solana.disconnect();
                        emitChange([]);
                    }
                },
                'standard:events': {
                    version: '1.0.0',
                    on: function(event, listener) {
                        if (event !== 'change') return function() {};
                        listenersWS.push(listener);
                        return function() {
                            listenersWS = listenersWS.filter(function(l) { return l !== listener; });
                        };
                    }
                },
                'solana:signTransaction': {
                    version: '1.0.0',
                    supportedTransactionVersions: ['legacy', 0],
                    signTransaction: async function() {
                        var inputs = Array.prototype.slice.call(arguments);
                        var outputs = [];
                        for (var i = 0; i < inputs.length; i++) {
                            var encoded = encodeTxInput(inputs[i] && inputs[i].transaction);
                            var result = await sendRequest('signTransaction', { transaction: encoded });
                            var signedB64 = (result && result.transaction) ? result.transaction : result;
                            outputs.push({ signedTransaction: base64ToBytes(signedB64) });
                        }
                        return outputs;
                    }
                },
                'solana:signAndSendTransaction': {
                    version: '1.0.0',
                    supportedTransactionVersions: ['legacy', 0],
                    signAndSendTransaction: async function() {
                        var inputs = Array.prototype.slice.call(arguments);
                        var outputs = [];
                        for (var i = 0; i < inputs.length; i++) {
                            var encoded = encodeTxInput(inputs[i] && inputs[i].transaction);
                            var result = await sendRequest('signAndSendTransaction', {
                                transaction: encoded,
                                options: (inputs[i] && inputs[i].options) || {}
                            });
                            var sig = (result && result.signature) ? result.signature : result;
                            outputs.push({
                                signature: typeof sig === 'string' ? base58ToBytes(sig) : sig
                            });
                        }
                        return outputs;
                    }
                },
                'solana:signMessage': {
                    version: '1.0.0',
                    signMessage: async function() {
                        var inputs = Array.prototype.slice.call(arguments);
                        var outputs = [];
                        for (var i = 0; i < inputs.length; i++) {
                            var msg = inputs[i] && inputs[i].message;
                            var res = await window.solana.signMessage(msg, 'utf8');
                            outputs.push({
                                signedMessage: msg,
                                signature: res.signature
                            });
                        }
                        return outputs;
                    }
                }
            },
            get accounts() { return accounts(); }
        };

        var registered = false;
        function doRegister(registerFn) {
            if (typeof registerFn !== 'function') return;
            try {
                registerFn(wallet);
                registered = true;
                console.log('SafeWallet: Wallet Standard registered as Phantom');
            } catch (e) {
                console.warn('SafeWallet register-wallet', e);
            }
        }

        // Official shape: detail IS the callback ({ register }) => register(wallet)
        function registerCallback(api) {
            doRegister(api && api.register ? api.register : api);
        }

        try {
            window.addEventListener('wallet-standard:app-ready', function(ev) {
                try { registerCallback(ev.detail); } catch (e) {}
            });
            window.dispatchEvent(new CustomEvent('wallet-standard:register-wallet', {
                detail: registerCallback
            }));
        } catch (e) { console.warn('SafeWallet wallet-standard init', e); }

        window.__safeWalletStandard = wallet;
        window.__safeWalletNotifyStandard = function() {
            emitChange(accounts());
        };
        window.__safeWalletReregisterStandard = function() {
            try {
                window.dispatchEvent(new CustomEvent('wallet-standard:register-wallet', {
                    detail: registerCallback
                }));
            } catch (e) {}
        };
    })();

    try {
        window.dispatchEvent(new Event('solana#initialized'));
    } catch (e) {}

    // Detach EVM injected session in-page so AppKit stops treating WC/MetaMask as active
    // while the UI network is Solana.
    window.__safeWalletDetachEvm = function() {
        try {
            if (!window.ethereum) return;
            window.ethereum.selectedAddress = null;
            if (window.ethereum._state) {
                window.ethereum._state.accounts = [];
                window.ethereum._state.isConnected = false;
            }
            if (typeof window.ethereum.emit === 'function') {
                window.ethereum.emit('accountsChanged', []);
                window.ethereum.emit('disconnect', { code: 4900, message: 'Switched to Solana' });
            }
            console.log('SafeWallet: detached EVM provider for Solana');
        } catch (e) { console.warn('SafeWallet detachEvm', e); }
    };

    // Clear stale AppKit flags from a previous DApp visit that block second-open reconnect.
    function clearAppKitSolanaStale() {
        try {
            var removeKeys = [
                '@appkit/disconnected_connector_id:solana:Phantom',
                '@appkit/disconnected_connector_id:solana:phantom',
                '@appkit/connection_status'
            ];
            for (var i = 0; i < removeKeys.length; i++) {
                try { localStorage.removeItem(removeKeys[i]); } catch (e) {}
            }
            // Wipe every disconnected_connector_id:*solana*Phantom* variant AppKit may write.
            try {
                for (var j = localStorage.length - 1; j >= 0; j--) {
                    var k = localStorage.key(j);
                    if (!k) continue;
                    if (/disconnected_connector_id.*solana/i.test(k) && /phantom/i.test(k)) {
                        localStorage.removeItem(k);
                    }
                }
            } catch (e) {}
        } catch (e) {}
    }

    function markAppKitSolanaPhantom() {
        try {
            clearAppKitSolanaStale();
            var keys = [
                '@appkit/connected_connector_id:solana',
                '@appkit/solana:connected_connector_id'
            ];
            for (var i = 0; i < keys.length; i++) {
                try { localStorage.setItem(keys[i], 'Phantom'); } catch (e) {}
            }
            try {
                var raw = localStorage.getItem('@appkit/connected_namespaces');
                var ns = raw ? JSON.parse(raw) : [];
                if (!Array.isArray(ns)) ns = [];
                if (ns.indexOf('solana') < 0) {
                    ns.push('solana');
                    localStorage.setItem('@appkit/connected_namespaces', JSON.stringify(ns));
                }
            } catch (e) {}
        } catch (e) {}
    }

    // AppKit / Pancake use web components + shadow DOM; pierce them when auto-clicking.
    function queryDeep(root, matcher) {
        var found = [];
        function walk(node) {
            if (!node) return;
            try {
                if (node.nodeType === 1 && matcher(node)) found.push(node);
            } catch (e) {}
            var children = node.children || [];
            for (var i = 0; i < children.length; i++) {
                var c = children[i];
                if (c.shadowRoot) walk(c.shadowRoot);
                walk(c);
            }
        }
        walk(root);
        return found;
    }

    function elText(el) {
        try {
            return ((el.innerText || el.textContent || el.getAttribute('name') ||
                el.getAttribute('title') || el.getAttribute('aria-label') || '') + '').trim();
        } catch (e) { return ''; }
    }

    function findConnectWalletButton() {
        return queryDeep(document.documentElement, function(el) {
            var tag = (el.tagName || '').toLowerCase();
            if (tag !== 'button' && el.getAttribute('role') !== 'button' && tag.indexOf('wui-') !== 0) {
                return false;
            }
            var t = elText(el);
            return /^connect wallet$/i.test(t) ||
                /^connect$/i.test(t) ||
                /连接钱包/.test(t) ||
                /^連接錢包$/.test(t);
        })[0] || null;
    }

    function findPhantomOption() {
        return queryDeep(document.documentElement, function(el) {
            var t = elText(el).toLowerCase();
            if (t.indexOf('phantom') < 0) return false;
            var tag = (el.tagName || '').toLowerCase();
            return tag === 'button' || el.getAttribute('role') === 'button' ||
                tag.indexOf('wui-') === 0 || tag.indexOf('w3m-') === 0 ||
                tag === 'wui-list-wallet' || tag === 'wui-list-item';
        })[0] || null;
    }

    function tryAppKitApiConnect() {
        try {
            var candidates = [
                window.appKit, window.modal, window.__appKit, window.__APP_KIT__,
                window.w3m, window.__W3M_CONTROLLER__, window.reownAppKit
            ];
            for (var i = 0; i < candidates.length; i++) {
                var kit = candidates[i];
                if (!kit) continue;
                if (typeof kit.connect === 'function') {
                    try { kit.connect('phantom'); return true; } catch (e) {}
                    try { kit.connect({ id: 'Phantom', namespace: 'solana' }); return true; } catch (e) {}
                }
                if (typeof kit.connectWallet === 'function') {
                    try { kit.connectWallet({ name: 'Phantom', id: 'Phantom' }, 'solana'); return true; } catch (e) {}
                }
                if (typeof kit.open === 'function') {
                    try { kit.open({ view: 'Connect', namespace: 'solana' }); return true; } catch (e) {}
                }
            }
        } catch (e) {}
        return false;
    }

    function isSolanaSwapUi() {
        try {
            var pageText = (document.body && document.body.innerText) || '';
            if (/from solana|to solana|从\s*solana|從\s*solana/i.test(pageText)) return true;
            // Network/menu chip selected as Solana while connect CTA is visible.
            if (!findConnectWalletButton()) return false;
            return queryDeep(document.documentElement, function(el) {
                var t = elText(el);
                return /^solana$/i.test(t) || /^solana\s*mainnet$/i.test(t);
            }).length > 0;
        } catch (e) { return false; }
    }

    function needsSolanaWalletConnect() {
        return !!findConnectWalletButton() && isSolanaSwapUi();
    }

    // Auto-select Phantom in AppKit without requiring a manual tap.
    // succeeded=true only after Connect Wallet disappears following a Phantom click.
    // Timed-out attempts stay retryable when the user later switches to Solana.
    var autoConnectState = {
        active: false,
        clickedConnect: false,
        clickedPhantom: false,
        succeeded: false,
        observer: null,
        timer: null
    };

    function stopAutoConnect(success) {
        autoConnectState.active = false;
        if (success) {
            autoConnectState.succeeded = true;
            markAppKitSolanaPhantom();
        }
        if (autoConnectState.observer) {
            try { autoConnectState.observer.disconnect(); } catch (e) {}
            autoConnectState.observer = null;
        }
        if (autoConnectState.timer) {
            clearInterval(autoConnectState.timer);
            autoConnectState.timer = null;
        }
    }

    function tickAutoConnectPhantom() {
        if (autoConnectState.succeeded || !autoConnectState.active) return;
        try {
            // Success: we opened the modal / clicked Phantom and Connect Wallet is gone.
            if (autoConnectState.clickedPhantom && !findConnectWalletButton()) {
                console.log('SafeWallet: AppKit Solana appears connected via Phantom');
                stopAutoConnect(true);
                return;
            }

            var phantom = findPhantomOption();
            if (phantom) {
                console.log('SafeWallet: auto-clicking Phantom in AppKit modal');
                autoConnectState.clickedPhantom = true;
                try { phantom.click(); } catch (e) {}
                return;
            }

            if (!autoConnectState.clickedConnect) {
                // Only drive the modal when a connect CTA is visible.
                if (!findConnectWalletButton() && !isSolanaSwapUi()) return;

                clearAppKitSolanaStale();
                if (tryAppKitApiConnect()) {
                    autoConnectState.clickedConnect = true;
                    return;
                }
                var connectBtn = findConnectWalletButton();
                if (connectBtn) {
                    console.log('SafeWallet: auto-opening Connect Wallet for Phantom');
                    autoConnectState.clickedConnect = true;
                    try { connectBtn.click(); } catch (e) {}
                }
            }
        } catch (e) {
            console.warn('SafeWallet autoConnect tick', e);
        }
    }

    function startAutoConnectPhantom(reason, force) {
        if (autoConnectState.succeeded && !force) return;
        if (autoConnectState.active && !force) return;
        // Never drive the connect modal unless Solana UI is active (avoids BSC false starts).
        if (!isSolanaSwapUi()) {
            console.log('SafeWallet: skip auto Phantom (' + reason + ') — not on Solana UI');
            return;
        }
        if (force) {
            stopAutoConnect(false);
            autoConnectState.succeeded = false;
        }
        console.log('SafeWallet: start auto Phantom connect (' + reason + ')');
        autoConnectState.active = true;
        autoConnectState.clickedConnect = false;
        autoConnectState.clickedPhantom = false;
        clearAppKitSolanaStale();
        window.__safeWalletReregisterStandard && window.__safeWalletReregisterStandard();
        window.__safeWalletNotifyStandard && window.__safeWalletNotifyStandard();

        tickAutoConnectPhantom();
        if (autoConnectState.observer) {
            try { autoConnectState.observer.disconnect(); } catch (e) {}
        }
        autoConnectState.observer = new MutationObserver(function() {
            if (autoConnectState.active && !autoConnectState.succeeded) tickAutoConnectPhantom();
        });
        try {
            autoConnectState.observer.observe(document.documentElement, {
                childList: true, subtree: true, characterData: true
            });
        } catch (e) {}

        // Retry for ~20s while AppKit finishes the Solana network switch / second-open hydrate.
        var attempts = 0;
        if (autoConnectState.timer) clearInterval(autoConnectState.timer);
        autoConnectState.timer = setInterval(function() {
            attempts++;
            if (autoConnectState.succeeded) {
                stopAutoConnect(true);
                return;
            }
            if (attempts > 40) {
                console.log('SafeWallet: auto Phantom connect timed out (will retry on Solana UI)');
                stopAutoConnect(false);
                return;
            }
            tickAutoConnectPhantom();
        }, 500);
    }

    // Called from native after WalletConnect (eip155) drops / Solana inject / second open.
    window.__safeWalletPromoteSolana = function(force) {
        clearAppKitSolanaStale();
        // Only detach EVM when Solana UI is showing — otherwise second/first open on BSC
        // would wipe the injected ethereum session too early.
        if (isSolanaSwapUi()) {
            window.__safeWalletDetachEvm();
        }
        return window.solana.connect({}).then(function(res) {
            console.log('SafeWallet: promoted solana connect', res && res.publicKey && res.publicKey.toString());
            try {
                window.__safeWalletReregisterStandard && window.__safeWalletReregisterStandard();
                window.__safeWalletNotifyStandard && window.__safeWalletNotifyStandard();
                window.dispatchEvent(new Event('solana#initialized'));
                startAutoConnectPhantom(force ? 'force-promote' : 'promote', !!force);
            } catch (e) {}
            return res;
        });
    };

    // Re-entry for second DApp open / reinject: reset gates and retry when Solana UI is ready.
    window.__safeWalletForceAutoConnect = function(reason) {
        try {
            clearAppKitSolanaStale();
            autoConnectState.succeeded = false;
            if (autoConnectState.active) stopAutoConnect(false);
            window.__safeWalletPromoteSolana(true);
            var delays = [1200, 3500, 7000];
            for (var i = 0; i < delays.length; i++) {
                (function(delay, tag) {
                    setTimeout(function() {
                        if (autoConnectState.succeeded) return;
                        if (!needsSolanaWalletConnect()) return;
                        startAutoConnectPhantom((reason || 'force') + '-' + tag, true);
                    }, delay);
                })(delays[i], String(i));
            }
        } catch (e) { console.warn('SafeWallet forceAutoConnect', e); }
    };

    // Watch for Pancake switching UI to Solana while still showing Connect Wallet.
    (function watchSolanaConnectNeeded() {
        var lastKick = 0;
        function maybeKick() {
            var now = Date.now();
            if (now - lastKick < 2000) return;
            if (!needsSolanaWalletConnect()) return;
            autoConnectState.succeeded = false;
            if (autoConnectState.active) return;
            lastKick = now;
            window.__safeWalletForceAutoConnect('watch');
        }
        setInterval(maybeKick, 1000);
        try {
            new MutationObserver(maybeKick).observe(document.documentElement, {
                childList: true, subtree: true
            });
        } catch (e) {}
    })();

    console.log('SafeWallet: window.solana injected (pubkey=' + syncedPubkey + ')');
    clearAppKitSolanaStale();

    // Auto-connect when we already know the wallet pubkey (same account as EVM session).
    if (syncedPubkey) {
        setTimeout(function() {
            try {
                window.solana.isConnected = true;
                emit('connect', window.solana.publicKey);
                emit('accountChanged', window.solana.publicKey);
                window.__safeWalletNotifyStandard && window.__safeWalletNotifyStandard();
            } catch (e) {}
        }, 0);
        // Staggered promote covers slow second-open AppKit hydration.
        setTimeout(function() { try { window.__safeWalletForceAutoConnect('boot-0.5'); } catch (e) {} }, 500);
        setTimeout(function() { try { window.__safeWalletForceAutoConnect('boot-2'); } catch (e) {} }, 2000);
        setTimeout(function() { try { window.__safeWalletForceAutoConnect('boot-5'); } catch (e) {} }, 5000);
        setTimeout(function() { try { window.__safeWalletForceAutoConnect('boot-8'); } catch (e) {} }, 8000);
    }
})();
        """.trimIndent()
    }
}
