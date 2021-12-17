package com.aa.binarb.service.dex.exception;

import java.util.List;

public class BlockchainNodesNotResponding extends RuntimeException {
    public BlockchainNodesNotResponding(List<String> nodesEndpoint) {
        super(String.format("Blockchain nodes %s are not responding", nodesEndpoint));
    }
}
