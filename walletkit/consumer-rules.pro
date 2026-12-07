# Gson DTOs deserialized reflectively (Retrofit / Room converters / assets).
# R8 full mode: hard -keep on namespaces (surgical class keeps still rename fields).
-keep class io.horizontalsystems.walletkit.modules.dapp.** { *; }
-keep class io.horizontalsystems.walletkit.modules.safe4.** { *; }
-keep class io.horizontalsystems.walletkit.modules.contacts.** { *; }
-keep class io.horizontalsystems.walletkit.modules.multiswap.providers.** { *; }
-keep class io.horizontalsystems.walletkit.core.providers.** { *; }
-keep class io.horizontalsystems.walletkit.core.address.** { *; }
-keep class io.horizontalsystems.walletkit.core.managers.MiniAppRegisterService { *; }
-keep class io.horizontalsystems.walletkit.core.managers.MiniAppRegisterService$** { *; }
-keep class io.horizontalsystems.walletkit.core.managers.ServiceWCWhitelist { *; }
-keep class io.horizontalsystems.walletkit.core.managers.ServiceWCWhitelist$** { *; }
-keep class io.horizontalsystems.walletkit.entities.** { *; }
-keep class io.horizontalsystems.walletkit.widgets.** { *; }
