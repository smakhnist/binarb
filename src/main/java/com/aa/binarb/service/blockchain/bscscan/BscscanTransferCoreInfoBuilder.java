package com.aa.binarb.service.blockchain.bscscan;

import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResult;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptLog;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResult;
import com.aa.binarb.service.blockchain.bscscan.dto.TransferCoreInfo;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.dto.TokenInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.utils.Numeric;
import org.web3j.utils.Bytes;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class BscscanTransferCoreInfoBuilder extends AbstractCoreInfoBuilder{

    public BscscanTransferCoreInfoBuilder(DEXService dexService) {
        super(dexService);
    }

    public TransferCoreInfo build(GetTransactionByHashResult transactionByHashResult, GetTransactionReceiptResult transactionReceiptResult, double bnbUsdPrice) {
        TransferCoreInfo transferCoreInfo = TransferCoreInfo.builder()
                .gas(Numeric.decodeQuantity(transactionByHashResult.getGas()))
                .gasPrice(Numeric.decodeQuantity(transactionByHashResult.getGasPrice()))
                .gasUsed(Numeric.decodeQuantity(transactionReceiptResult.getGasUsed()))
                .bnbUsdPrice(bnbUsdPrice)
                .build();

        double fee = GAS_MULTIPLIER.multiply(new BigDecimal(transferCoreInfo.getGasPrice())
                .multiply(GAS_MULTIPLIER).multiply(new BigDecimal(transferCoreInfo.getGasUsed()))).doubleValue();
        transferCoreInfo.setFee(fee);
        transferCoreInfo.setFeeUsd(fee * bnbUsdPrice);

        List<GetTransactionReceiptLog> transferTopics =
                transactionReceiptResult.getLogs().stream().filter(getTransactionReceiptLog -> !getTransactionReceiptLog.getTopics().get(2).equals(TRANSFER_COMMISSIONS_RECEIVER)).collect(Collectors.toList());

        if (transferTopics.size() != 1) {
            throw new IllegalStateException(String.format("Transfer topics must be equal 1. Tx hash: %s", transactionByHashResult.getHash()));
        }

        GetTransactionReceiptLog transferLog = transferTopics.get(0);
        transferCoreInfo.setSender(convertHex(transferLog.getTopics().get(1)));
        transferCoreInfo.setRecipient(convertHex(transferLog.getTopics().get(2)));

        TokenInfo tokenInfo = getTokenInfo(transferLog.getAddress());
        transferCoreInfo.setSymbol(tokenInfo.getSymbol());

        double value = getValue(transferLog.getData(), tokenInfo.getDecimals());
        transferCoreInfo.setValue(value);

        return transferCoreInfo;
    }

    private String convertHex(String hexString) {
        byte[] bytes = Bytes.trimLeadingZeroes(Numeric.hexStringToByteArray(hexString));
        return Numeric.toHexString(bytes);
    }
}
