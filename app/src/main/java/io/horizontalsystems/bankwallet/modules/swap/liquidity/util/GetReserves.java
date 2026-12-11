package io.horizontalsystems.bankwallet.modules.swap.liquidity.util;

import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.protocol.Web3j;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

public class GetReserves {

    /**
     * @return reserves [r0, r1], or null when the pair contract does not exist / has no data
     *         (not a network error — callers should not retry)
     */
    public static BigInteger[] getReserves(Web3j web3j, String pairAddress) throws Exception {
        String encode = FunctionEncoder.encode(MethodID.generate("getReserves()"), new ArrayList<>());
        String raw = ReadonlyContractCall.call(web3j, Constants.NULL_ADDRESS, pairAddress, encode);
        if (raw == null || raw.equals("0x") || raw.length() <= 2) {
            // Empty eth_call result → no pair deployed at CREATE2 address
            return null;
        }
        List outputTypes = new ArrayList<TypeReference<Type>>();
        outputTypes.add(new TypeReference<Uint256>() {});
        outputTypes.add(new TypeReference<Uint256>() {});
        outputTypes.add(new TypeReference<Uint256>() {});
        List<Type> result = FunctionReturnDecoder.decode(raw, outputTypes);
        if (result == null || result.size() < 2) {
            return null;
        }
        return new BigInteger[]{
                ((Uint256) result.get(0)).getValue(),
                ((Uint256) result.get(1)).getValue()
        };
    }

}
