package com.aa.binarb.domain;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;

public enum DexInfo {
    PANCAKESWAP("0x0BFbCF9fa4f9C56B0F40a671Ad40E0805A091865",
            "0x13f4EA83D0bd40E75C8222255bc855a974568Dd4",
            "0xB048Bbc1Ee6b733FFfCFb9e9CeF7375518e25997",
            Arrays.asList(100, 500, 2500, 10000)),
    UNISWAP("0xdB1d10011AD0Ff90774D0C6Bb92e5C5c8b4461F7",
            "0xB971eF87ede563556b2ED4b1C0b0019111Dd85d2",
            "0x78D78E420Da98ad378D7799bE8f4AF69033EB077",
            Arrays.asList(100, 500, 2500, 10000));

    @Getter
    private String factoryTokenId;

    @Getter
    private String routerTokenId;
    @Getter
    private String quoterTokenId;
    @Getter
    private List<Integer> availableFees;

    DexInfo(String factoryTokenId, String routerTokenId, String quoterTokenId, List<Integer> availableFees) {
        this.factoryTokenId = factoryTokenId;
        this.routerTokenId = routerTokenId;
        this.quoterTokenId = quoterTokenId;
        this.availableFees = availableFees;
    }
}
