package com.aa.binarb.service.blockchain.price.service.web3j;

import io.reactivex.functions.Action;
import lombok.extern.slf4j.Slf4j;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.filters.Callback;

import org.web3j.protocol.core.filters.LogFilter;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.core.methods.response.Log;

import java.util.List;

@Slf4j
public class CustomLogFilter extends LogFilter {
    Action onProcessed;
    public CustomLogFilter(Web3j web3j, Callback<Log> callback, EthFilter ethFilter, Action onProcessed) {
        super(web3j, callback, ethFilter);
        this.onProcessed = onProcessed;
    }

    @Override
    protected void process(List<EthLog.LogResult> logResults) {
        super.process(logResults);
        try {
            onProcessed.run();
        }catch (Exception e) {
            log.error("Exception while call onProcessed event", e);
        }
    }

    @Override
    public void cancel() {
        try {
            super.cancel();
        }catch (org.web3j.protocol.core.filters.FilterException e) {
            log.error("Filter exception on cancel", e);
        }
    }
}
