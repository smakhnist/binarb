package com.aa.binarb.service.blockchain.transaction;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.transaction.TransactionReceiptResponse;
import com.aa.binarb.service.blockchain.BlockchainUtils;
import static com.aa.binarb.service.blockchain.BlockchainUtils.getWeb3jService;
import com.aa.binarb.service.blockchain.TokenInfoService;
import com.aa.binarb.service.blockchain.abi.CoinAbi;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import com.aa.binarb.service.blockchain.dto.TokenInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.EventValues;
import org.web3j.abi.datatypes.Address;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.EthGetTransactionReceipt;
import org.web3j.protocol.core.methods.response.EthTransaction;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.Transaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tx.Contract;
import org.web3j.utils.Numeric;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DefaultBlockchainTransactionInfoService implements BlockchainTransactionInfoService{

    private static final String TRANSFER_COMMISSIONS_RECEIVER = "0x0000000000000000000000000000000000000000000000000000000000000000";
    private static final BigDecimal GAS_MULTIPLIER = new BigDecimal("0.000000001");

    private Web3j web3j;

    private final TokenInfoService tokenInfoService;

    private final String transferHash = EventEncoder.encode(CoinAbi.TRANSFER_EVENT);

    @Value("${blockchain.info.node.url}")
    private String NODE_URL;

    @Value("${blockchain.info.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.info.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;


    @PostConstruct
    private void postConstruct() {
        web3j = Web3j.build(getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));
    }

    @Override
    public TransactionReceiptResponse getTransactionReceiptResponse(String transactionHash) {
        return new TransactionReceiptResponse(getTransactionReceipt(transactionHash));
    }

    @Override
    public SwapCoreInfo buildSwapCoreInfo(String transactionHash, TransactionReceiptResponse transactionReceiptResponse, double chainCoinUsdPrice) {
        Transaction transaction = getTransaction(transactionHash);
        TransactionReceipt transactionReceipt = transactionReceiptResponse.getTransactionReceipt();

        SwapCoreInfo swapCoreInfo = SwapCoreInfo.builder()
                .bnbUsdPrice(0.0)
                .gas(transaction.getGas())
                .gasPrice(transaction.getGasPrice())
                .gasUsed(transactionReceipt.getGasUsed())
                .bnbUsdPrice(chainCoinUsdPrice)
                .build();

        List<Log> eventLogs = transactionReceipt.getLogs();
        List<Log> transferLogs = eventLogs.stream().filter(eventLog -> eventLog.getTopics().get(0).equals(transferHash) && !eventLog.getTopics().get(2).equals(TRANSFER_COMMISSIONS_RECEIVER))
                .collect(Collectors.toList());


        if (transferLogs.isEmpty()) {
            // if transaction in bnb
            TokenInfo tokenInfo = tokenInfoService.getTokenInfo(ConfigurationConstants.BNB_ADDRESS);
            double value = BlockchainUtils.fromWei(transaction.getValue(), tokenInfo.getDecimals());

            swapCoreInfo.setFromSymbol(tokenInfo.getSymbol());
            swapCoreInfo.setToSymbol(tokenInfo.getSymbol());
            swapCoreInfo.setFromValue(value);
            swapCoreInfo.setToValue(value);
        } else if (transferLogs.size() == 1) {
            // if transfer coin
            Log eventLog = transferLogs.get(0);
            TokenInfo tokenInfo = tokenInfoService.getTokenInfo(eventLog.getAddress());
            EventValues eventValues = Contract.staticExtractEventParameters(CoinAbi.TRANSFER_EVENT, eventLog);
            double value = BlockchainUtils.fromWei((BigInteger) eventValues.getNonIndexedValues().get(0).getValue(), tokenInfo.getDecimals());

            swapCoreInfo.setFromSymbol(tokenInfo.getSymbol());
            swapCoreInfo.setToSymbol(tokenInfo.getSymbol());
            swapCoreInfo.setFromValue(value);
            swapCoreInfo.setToValue(value);
        } else {
            // if swap
            String swapContractAddress = transactionReceipt.getTo();
            Log logFrom = null;
            Log logTo = null;

            for (int i = 0; i < transferLogs.size(); i++) {
                Log eventLog = transferLogs.get(i);
                Address address = new Address(eventLog.getTopics().get(1));
                if (address.toString().equalsIgnoreCase(swapContractAddress)) {
                    logFrom = eventLog;
                    break;
                }
            }
            if (logFrom == null) {
                throw new RuntimeException("Failed to find logFrom");
            }

            for (int i = transferLogs.size() - 1; i >= 0; i--) {
                Log eventLog = transferLogs.get(i);
                Address address = new Address(eventLog.getTopics().get(2));
                if (address.toString().equalsIgnoreCase(swapContractAddress)) {
                    logTo = eventLog;
                    break;
                }

            }

            if (logTo == null) {
                throw new RuntimeException("Failed to find logTo");
            }

            EventValues eventValuesFrom = Contract.staticExtractEventParameters(CoinAbi.TRANSFER_EVENT, logFrom);
            TokenInfo coinFrom = tokenInfoService.getTokenInfo(logFrom.getAddress());
            double fromValue = BlockchainUtils.fromWei((BigInteger) eventValuesFrom.getNonIndexedValues().get(0).getValue(), coinFrom.getDecimals());

            EventValues eventValuesTo = Contract.staticExtractEventParameters(CoinAbi.TRANSFER_EVENT, logTo);
            TokenInfo coinTo = tokenInfoService.getTokenInfo(logTo.getAddress());
            double toValue = BlockchainUtils.fromWei((BigInteger) eventValuesTo.getNonIndexedValues().get(0).getValue(), coinTo.getDecimals());

            swapCoreInfo.setFromSymbol(coinFrom.getSymbol());
            swapCoreInfo.setToSymbol(coinTo.getSymbol());
            swapCoreInfo.setFromValue(fromValue);
            swapCoreInfo.setToValue(toValue);
        }

        double fee = GAS_MULTIPLIER.multiply(new BigDecimal(swapCoreInfo.getGasPrice())
                .multiply(GAS_MULTIPLIER).multiply(new BigDecimal(swapCoreInfo.getGasUsed()))).doubleValue();
        swapCoreInfo.setFee(fee);
        swapCoreInfo.setFeeUsd(fee * chainCoinUsdPrice);

        return swapCoreInfo;
    }

    private Transaction getTransaction(String tx) {
        EthTransaction transaction;
        try {
            transaction = web3j.ethGetTransactionByHash(tx).send();
        } catch (IOException e) {
            throw new RuntimeException("Failed to get transaction", e);
        }
        
        if (transaction.getResult() == null) {
            throw new RuntimeException(String.format("Transaction %s is null", tx));
        }

        return transaction.getResult();
    }

    private TransactionReceipt getTransactionReceipt(String transactionHash) {
        EthGetTransactionReceipt transactionReceipt;
        try {
            transactionReceipt = web3j.ethGetTransactionReceipt(transactionHash).send();
        } catch (IOException e) {
            throw new RuntimeException("Failed to get transaction receipt", e);
        }

        return transactionReceipt.getResult();
    }
}
