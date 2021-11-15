package com.aa.binarb.service.blockchain.bscscan;


import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

import com.aa.binarb.exception.RetrieveTokenInfoException;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResult;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptLog;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResult;
import com.aa.binarb.service.blockchain.bscscan.dto.TransactionCoreInfo;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.dto.TokenInfo;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.web3j.utils.Numeric;

@Component
@RequiredArgsConstructor
@Slf4j
public class BscscanCoreInfoBuilder {
    private static final BigDecimal GAS_MULTIPLIER = new BigDecimal("0.000000001");

    private final DEXService dexService;

    @Value("${bscscan.transfer.event.topic.hash}")
    private String TRANSFER_EVENT_TOPIC;

    private String TRANSFER_COMMISSIONS_RECEIVER = "0x0000000000000000000000000000000000000000000000000000000000000000";

    public TransactionCoreInfo build(GetTransactionByHashResult transactionByHashResult, GetTransactionReceiptResult transactionReceiptResult, double bnbUsdPrice) {
        TransactionCoreInfo transactionCoreInfo = TransactionCoreInfo.builder()
                .gas(Numeric.decodeQuantity(transactionByHashResult.getGas()))
                .gasPrice(Numeric.decodeQuantity(transactionByHashResult.getGasPrice()))
                .gasUsed(Numeric.decodeQuantity(transactionReceiptResult.getGasUsed()))
                .bnbUsdPrice(bnbUsdPrice)
                .build();

        double fee = GAS_MULTIPLIER.multiply(new BigDecimal(transactionCoreInfo.getGasPrice())
                    .multiply(GAS_MULTIPLIER).multiply(new BigDecimal(transactionCoreInfo.getGasUsed()))).doubleValue();
        transactionCoreInfo.setFee(fee);
        transactionCoreInfo.setFeeUsd(fee * bnbUsdPrice);

        List<GetTransactionReceiptLog> transferTopics =
                transactionReceiptResult.getLogs().stream().filter(
                        getTransactionReceiptLog -> getTransactionReceiptLog.getTopics().get(0).equals(TRANSFER_EVENT_TOPIC) &&
                        !getTransactionReceiptLog.getTopics().get(2).equals(TRANSFER_COMMISSIONS_RECEIVER))
                        .collect(Collectors.toList());

        if (transferTopics.size() < 2) {
            throw new IllegalStateException(String.format("Transfer topics must be greater or equal 2. Tx hash: %s", transactionByHashResult.getHash()));
        }

        GetTransactionReceiptLog logFrom = transferTopics.get(0);
        GetTransactionReceiptLog logTo = transferTopics.get(transferTopics.size() - 1);

        TokenInfo tokenInfoFrom = getTokenInfo(logFrom.getAddress());
        TokenInfo tokenInfoTo = getTokenInfo(logTo.getAddress());

        transactionCoreInfo.setFromSymbol(tokenInfoFrom.getSymbol());
        transactionCoreInfo.setToSymbol(tokenInfoTo.getSymbol());

        double fromValue = getValue(logFrom.getData(), tokenInfoFrom.getDecimals());
        double toValue = getValue(logTo.getData(), tokenInfoTo.getDecimals());

        transactionCoreInfo.setFromValue(fromValue);
        transactionCoreInfo.setToValue(toValue);

        return transactionCoreInfo;
    }

    private TokenInfo getTokenInfo(String address) {
        TokenInfoResponse tokenInfoResponse = dexService.tokenInfo(address);
        if (!"0".equals(tokenInfoResponse.getError())) {
            throw new RetrieveTokenInfoException(String.format("Unable to retrieve tokenInfo for %s. Error:%s, code:%s", address, tokenInfoResponse.getError(), tokenInfoResponse.getReason()));
        }
        return tokenInfoResponse.getInfo();
    }

    private double getValue(String data, int decimals) {
        BigDecimal initSize = new BigDecimal(Numeric.decodeQuantity(data));
        BigDecimal divider = BigDecimal.valueOf(Math.pow(10, decimals));
        return initSize.divide(divider, decimals, RoundingMode.HALF_EVEN).doubleValue();
    }

}
