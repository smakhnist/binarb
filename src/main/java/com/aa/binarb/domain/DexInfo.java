package com.aa.binarb.domain;

import lombok.Getter;

public enum DexInfo {
    PANCAKESWAP("0x10ED43C718714eb63d5aA57B78B54704E256024E", "0xca143ce32fe78f1f7019d7d551a6402fc5350c73",
            "00fb7f630766e6a796048ea87d01acd3068e8ff67d078148a3fa3f4a84f69bd5", new DexCommissions(9975, 10000), SwapContractVersion.V2),
    BISWAP("0x3a6d8cA21D1CF76F653A67577FA0D27453350dD8", "0x858e3312ed3a876947ea49d572a7c42de08af7ee",
            "0xfea293c909d87cd4153593f077b76bb7e94340200f4ee84211ae8e4f9bd7ffdf", new DexCommissions(1000, 1000), SwapContractVersion.V2),
    // BAKERYSWAP("0xcde540d7eafe93ac5fe6233bee57e1270d3e330f", "0x01bf7c66c6bd861915cdaae475042d3c4bae16a7",
    //         "e2e87433120e32c4738a7d8f3271f3d872cbe16241d67537139158d90bac61d3", new DexCommissions(997, 1000)),
    APESWAP("0xcf0febd3f17cef5b47b0cd257acf6025c5bff3b7", "0x0841bd0b734e4f5853f0dd8d7ea041c241fb0da6",
            "f4ccce374816856d11f00e4069e7cada164065686fbef53c6167a63ec2fd8c5b", new DexCommissions(998, 1000), SwapContractVersion.V2),
    MDEX("0x0384e9ad329396c3a6a401243ca71633b2bc4333", "0x3cd1c46068daea5ebb0d3f55f6915b10648062b8",
            "0x0d994d996174b05cfc7bed897dc1b20b4c458fc8d64fe98bc78b3c64a6b4d093", new DexCommissions(10000, 10000), SwapContractVersion.V2),
    PANCAKESWAP_V3("0x10ED43C718714eb63d5aA57B78B54704E256024E", "0xca143ce32fe78f1f7019d7d551a6402fc5350c73",
            "00fb7f630766e6a796048ea87d01acd3068e8ff67d078148a3fa3f4a84f69bd5", new DexCommissions(9975, 10000), SwapContractVersion.V2);

    @Getter
    private String contractTokenId;

    @Getter
    private String factoryContractTokenId;

    @Getter
    private DexCommissions dexInfoDefaultCommissions;

    @Getter
    private final String pairInitHash;

    @Getter SwapContractVersion swapContractVersion;

    DexInfo(String contractTokenId, String factoryContractTokenId, String pairInitHash, DexCommissions dexCommissions, SwapContractVersion swapContractVersion) {
        this.contractTokenId = contractTokenId;
        this.factoryContractTokenId = factoryContractTokenId;
        this.dexInfoDefaultCommissions = dexCommissions;
        this.pairInitHash = pairInitHash;
        this.swapContractVersion = swapContractVersion;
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
