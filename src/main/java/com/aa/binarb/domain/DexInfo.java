package com.aa.binarb.domain;

import lombok.Getter;

public enum DexInfo {
    PANCAKESWAP("0x10ED43C718714eb63d5aA57B78B54704E256024E", "0xca143ce32fe78f1f7019d7d551a6402fc5350c73", 9975, 10000),
    BISWAP("0x3a6d8cA21D1CF76F653A67577FA0D27453350dD8", "0x858e3312ed3a876947ea49d572a7c42de08af7ee", 1000, 1000),
    BAKERYSWAP("0xcde540d7eafe93ac5fe6233bee57e1270d3e330f", "0x01bf7c66c6bd861915cdaae475042d3c4bae16a7", 997, 1000),
    APESWAP("0xcf0febd3f17cef5b47b0cd257acf6025c5bff3b7", "0x0841bd0b734e4f5853f0dd8d7ea041c241fb0da6", 998, 1000),
    MDEX("0x0384e9ad329396c3a6a401243ca71633b2bc4333", "0x3cd1c46068daea5ebb0d3f55f6915b10648062b8", 9970, 10000);

    @Getter
    private String contractTokenId;

    @Getter
    private String factoryContractTokenId;

    @Getter
    int dexFeeValue;

    @Getter
    int dexFeeBase;

    DexInfo(String contractTokenId, String factoryContractTokenId, int dexFeeValue, int dexFeeBase) {
        this.contractTokenId = contractTokenId;
        this.factoryContractTokenId = factoryContractTokenId;
        this.dexFeeValue = dexFeeValue;
        this.dexFeeBase = dexFeeBase;
    }

    public static DexInfo fromContractTokenId(String contractTokenId) {
        for (DexInfo dexInfo : values()) {
            if (dexInfo.getContractTokenId().equalsIgnoreCase(contractTokenId)) {
                return dexInfo;
            }
        }
        throw new IllegalArgumentException(String.format("Undefined Dex contractTokenIs '%s'", contractTokenId));
    }
}
