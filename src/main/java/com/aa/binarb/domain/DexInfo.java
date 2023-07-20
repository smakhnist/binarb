package com.aa.binarb.domain;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;

public enum DexInfo {
    PANCAKESWAP("0x0BFbCF9fa4f9C56B0F40a671Ad40E0805A091865",
            "0x13f4EA83D0bd40E75C8222255bc855a974568Dd4",
            "0xB048Bbc1Ee6b733FFfCFb9e9CeF7375518e25997",
            "0x41ff9aa7e16b8b1a8a8dc4f0efacd93d02d071c9",
            "0x6ce8eb472fa82df5469c6ab6d485f17c3ad13c8cd7af59b3d4a8026c5ce0f7e2",
            Arrays.asList(100, 500, 2500, 10000)),
    UNISWAP("0xdB1d10011AD0Ff90774D0C6Bb92e5C5c8b4461F7",
            "0xB971eF87ede563556b2ED4b1C0b0019111Dd85d2",
            "0x78D78E420Da98ad378D7799bE8f4AF69033EB077",
            "0xdB1d10011AD0Ff90774D0C6Bb92e5C5c8b4461F7",
            "0xe34f199b19b2b4f47f68442619d555527d244f78a3297ea89325f843f87b8b54",
            Arrays.asList(100, 500, 2500, 10000));

    @Getter
    private String factoryTokenId;

    @Getter
    private String routerTokenId;
    @Getter
    private String quoterTokenId;

    @Getter
    private String deployerTokenId;

    @Getter
    private String initCodeHash;
    @Getter
    private List<Integer> availableFees;

    DexInfo(String factoryTokenId, String routerTokenId, String quoterTokenId, String deployerTokenId, String initCodeHash, List<Integer> availableFees) {
        this.factoryTokenId = factoryTokenId;
        this.routerTokenId = routerTokenId;
        this.quoterTokenId = quoterTokenId;
        this.availableFees = availableFees;
        this.deployerTokenId = deployerTokenId;
        this.initCodeHash = initCodeHash;
    }
}
