package com.aa.binarb.service.blockchain.transaction;

import com.aa.binarb.domain.transaction.TransactionReceiptApiResponse;
import com.aa.binarb.exception.ExternalApiException;
import com.aa.binarb.service.blockchain.bscscan.BscscanService;
import com.aa.binarb.service.blockchain.bscscan.BscscanSwapCoreInfoBuilder;
import com.aa.binarb.service.blockchain.bscscan.dto.BnbPricePriceResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.BscscanTransactionReceiptResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.SwapCoreInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BnbViaBscscanTransactionInfoService implements BlockchainTransactionInfoService {
    private final BscscanService bscscanService;
    private final BscscanSwapCoreInfoBuilder bscscanSwapCoreInfoBuilder;

    @Override
    public TransactionReceiptApiResponse getTransactionReceiptApiResponse(String transactionHash) {
        return bscscanService.getTransactionReceipt(transactionHash);
    }

    @Override
    public double getCurrentChainCoinPriceUsd() {
        try {
            BnbPricePriceResponse bnbPriceResponse = bscscanService.getBnbPrice();
            if ("1".equals(bnbPriceResponse.getStatus())) {
                return Double.parseDouble(bnbPriceResponse.getResult().getEthusd());
            } else {
                throw new ExternalApiException(String.format("Unable to get current BNB/USD price. Bscscan response:\n%s", bnbPriceResponse));
            }
        } catch (ExternalApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ExternalApiException("Unable to get current BNB/USD price", e);
        }
    }

    @Override
    public SwapCoreInfo buildSwapCoreInfo(String transactionHash, TransactionReceiptApiResponse transactionReceiptApiResponse, double chainCoinUsdPrice) {
        GetTransactionByHashResponse transactionByHashResponse = bscscanService.getTransactionByHash(transactionHash);
        BscscanTransactionReceiptResponse bscscanTransactionReceiptResponse = (BscscanTransactionReceiptResponse) transactionReceiptApiResponse;
        SwapCoreInfo swapCoreInfo = bscscanSwapCoreInfoBuilder.build(transactionByHashResponse.getResult(), bscscanTransactionReceiptResponse.getResult(), chainCoinUsdPrice);
        return swapCoreInfo;
    }
}
