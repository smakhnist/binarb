package com.aa.binarb.service.blockchain;

import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.dexrt.api.DexPathItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;


import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class GasEstimator {
    private final static int INITIAL_SWAP_GAS = 100000;
    private final static int GAS_PER_TOKEN = 30000;
    private final static double BNB_GAS_SIZE = 1.0E-9;
    private final static int REJECT_GAS = 120000;
    private final QuoteCurrencyHelper quoteCurrencyHelper;

    public double estimateGasUsd(List<DexPathItem> path, double gwei) {
        int totalGas = INITIAL_SWAP_GAS;
        List<String> tokensPath = new ArrayList<>();
        for (DexPathItem pathItem : path) {
            tokensPath.addAll(pathItem.getTokensPath());
            tokensPath.remove(tokensPath.get(tokensPath.size() - 1));
        }
        int totalSize = tokensPath.size() + 1;
        totalGas += totalSize * GAS_PER_TOKEN;
        double gasBnb = totalGas * gwei * BNB_GAS_SIZE;

        return quoteCurrencyHelper.getQuoteCurrencyPrice("BNB") * gasBnb;
    }

    public double estimateGasGwei(List<DexPathItem> path, double usd) {
        double usdPerGwei = estimateGasUsd(path, 1);
        return usd / usdPerGwei;
    }

    public double estimateRejectGas(double gwei) {
        double gasBnb = REJECT_GAS * gwei * BNB_GAS_SIZE;
        return quoteCurrencyHelper.getQuoteCurrencyPrice("BNB") * gasBnb;
    }
}
