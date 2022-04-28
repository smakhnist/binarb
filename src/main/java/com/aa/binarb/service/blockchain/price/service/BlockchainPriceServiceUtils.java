package com.aa.binarb.service.blockchain.price.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

public class BlockchainPriceServiceUtils {

    public static List<List<String>> generatePaths(List<String> input, int maxLen) {
        List<List<String>> result = new ArrayList<>();
        combinations(maxLen, input, result);
        return result;
    }

    public static BigInteger toWei(double amount, int decimals) {
        BigDecimal number = new BigDecimal(amount);
        return number.multiply(BigDecimal.TEN.pow(decimals)).toBigInteger();
    }

    public static double fromWei(BigInteger wei, int decimals) {
        return new BigDecimal(wei).divide(BigDecimal.TEN.pow(decimals)).doubleValue();
    }

    private static void combinations(int maxLen, List<String> input, List<List<String>> result) {
        int numArrays = (int) Math.pow(input.size(), maxLen);

        for (int i = 0; i < numArrays; i++) {
            result.add(new ArrayList<>());
        }
        for (int j = 0; j < maxLen; j++) {
            int period = (int) Math.pow(input.size(), maxLen - j - 1);
            for (int i = 0; i < numArrays; i++) {
                List<String> current = result.get(i);
                int index = i / period % input.size();
                if (!current.contains(input.get(index))) {
                    current.add(j, input.get(index));
                }
            }
        }
    }
}
