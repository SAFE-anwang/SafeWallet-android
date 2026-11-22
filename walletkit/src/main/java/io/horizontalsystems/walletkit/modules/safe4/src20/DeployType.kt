package io.horizontalsystems.walletkit.modules.safe4.src20

enum class DeployType(val type: Int) {
    SRC20(0),
    SRC20Mintable(1),
    SRC20Burnable(2);

    companion object {
        fun valueOf(value: Int): DeployType {
            return when (value) {
                0 -> SRC20
                1 -> SRC20Mintable
                else -> SRC20Burnable
            }
        }
    }
}
