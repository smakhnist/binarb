package com.aa.binarb.service.blockchain.bscscan;


import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

import com.aa.binarb.exception.RetrieveTokenInfoException;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResult;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptLog;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResult;
import com.aa.binarb.service.blockchain.bscscan.dto.SwapCoreInfo;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.dto.TokenInfo;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.dexserver.DexPriceServer;
import com.aa.binarb.service.dexserver.DexPriceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.web3j.utils.Numeric;

@Service
@Slf4j
public class BscscanSwapCoreInfoBuilder extends AbstractCoreInfoBuilder{
    @Value("${bscscan.swap.transfer.event.topic.hash}")
    private String TRANSFER_EVENT_TOPIC;

    public BscscanSwapCoreInfoBuilder(DEXService dexService) {
        super(dexService);
    }

    public SwapCoreInfo build(GetTransactionByHashResult transactionByHashResult, GetTransactionReceiptResult transactionReceiptResult, double bnbUsdPrice) {
        SwapCoreInfo swapCoreInfo = SwapCoreInfo.builder()
                .gas(Numeric.decodeQuantity(transactionByHashResult.getGas()))
                .gasPrice(Numeric.decodeQuantity(transactionByHashResult.getGasPrice()))
                .gasUsed(Numeric.decodeQuantity(transactionReceiptResult.getGasUsed()))
                .bnbUsdPrice(bnbUsdPrice)
                .build();

        double fee = GAS_MULTIPLIER.multiply(new BigDecimal(swapCoreInfo.getGasPrice())
                    .multiply(GAS_MULTIPLIER).multiply(new BigDecimal(swapCoreInfo.getGasUsed()))).doubleValue();
        swapCoreInfo.setFee(fee);
        swapCoreInfo.setFeeUsd(fee * bnbUsdPrice);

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

        swapCoreInfo.setFromSymbol(tokenInfoFrom.getSymbol());
        swapCoreInfo.setToSymbol(tokenInfoTo.getSymbol());

        double fromValue = getValue(logFrom.getData(), tokenInfoFrom.getDecimals());
        double toValue = getValue(logTo.getData(), tokenInfoTo.getDecimals());

        swapCoreInfo.setFromValue(fromValue);
        swapCoreInfo.setToValue(toValue);

        return swapCoreInfo;
    }

}
