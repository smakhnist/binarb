package com.aa.binarb.service.blockchain.bscscan;

import com.aa.binarb.exception.RetrieveTokenInfoException;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.dto.TokenInfo;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import lombok.RequiredArgsConstructor;
import org.web3j.utils.Numeric;

import java.math.BigDecimal;
import java.math.RoundingMode;

@RequiredArgsConstructor
public abstract class AbstractCoreInfoBuilder {
    protected static final BigDecimal GAS_MULTIPLIER = new BigDecimal("0.000000001");
    protected static String TRANSFER_COMMISSIONS_RECEIVER = "0x0000000000000000000000000000000000000000000000000000000000000000";

    private final DEXService dexService;

    protected TokenInfo getTokenInfo(String address) {
        TokenInfoResponse tokenInfoResponse = dexService.tokenInfo(address);
        if (!"0".equals(tokenInfoResponse.getError())) {
            throw new RetrieveTokenInfoException(String.format("Unable to retrieve tokenInfo for %s. Error:%s, code:%s", address, tokenInfoResponse.getError(), tokenInfoResponse.getReason()));
        }
        return tokenInfoResponse.getInfo();
    }

    protected double getValue(String data, int decimals) {
        BigDecimal initSize = new BigDecimal(Numeric.decodeQuantity(data));
        BigDecimal divider = BigDecimal.valueOf(Math.pow(10, decimals));
        return initSize.divide(divider, decimals, RoundingMode.HALF_EVEN).doubleValue();
    }
}
