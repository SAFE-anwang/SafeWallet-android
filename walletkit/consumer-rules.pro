# Gson DTOs deserialized reflectively (Retrofit / assets). R8 full mode
# otherwise renames or tree-shakes fields; Market DApp then loses ETH/BSC
# because onlyDex filters on null subType while mergeChainDApps still adds SAFE.
-keep class io.horizontalsystems.walletkit.modules.dapp.DAppItem { *; }
-keep class io.horizontalsystems.walletkit.modules.safe4.CustomToken { *; }
-keep class io.horizontalsystems.walletkit.modules.safe4.dapp.ManagedDAppItem { *; }
-keep class io.horizontalsystems.walletkit.modules.safe4.dapp.DraftDApp { *; }
