package com.aa.binarb.domain;

import lombok.Getter;

public enum DexName {
    PANCAKESWAP("0x10ED43C718714eb63d5aA57B78B54704E256024E"),
    BISWAP("0x3a6d8cA21D1CF76F653A67577FA0D27453350dD8"),
    BAKERYSWAP("0xcde540d7eafe93ac5fe6233bee57e1270d3e330f"),
    APESWAP("0xcf0febd3f17cef5b47b0cd257acf6025c5bff3b7");

    @Getter
    private String tokenId;

    DexName(String tokenId) {
        this.tokenId = tokenId;
    }
}
