package com.aa.binarb.service.blockchain.price.service.web3j;

import com.aa.binarb.util.ThreadUtil;
import io.reactivex.functions.Action;
import lombok.extern.slf4j.Slf4j;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.filters.Callback;

import org.web3j.protocol.core.filters.LogFilter;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.core.methods.response.Log;

import java.util.List;
import java.util.concurrent.ScheduledExecutorService;

@Slf4j
public class CustomLogFilter extends LogFilter {

    private final Action onProcessed;
    private static final int ATTEMPT_TO_RECREATE_FILTER_SECONDS = 5;

    public CustomLogFilter(Web3j web3j, Callback<Log> callback, EthFilter ethFilter, Action onProcessed) {
        super(web3j, callback, ethFilter);
        this.onProcessed = onProcessed;
    }

    @Override
    protected void process(List<EthLog.LogResult> logResults) {
        super.process(logResults);
        if (logResults.size() > 0) {
            try {
                onProcessed.run();
            } catch (Exception e) {
                log.error("Exception while call onProcessed event", e);
            }
        }
    }

    @Override
    public void run(ScheduledExecutorService scheduledExecutorService, long blockTime) {
        // Sometime after reinstallFilter we get exception
        // org.web3j.protocol.core.filters.FilterException: Invalid request: filter not found
        //
        // We want recreate filter after that exception
        try {
            super.run(scheduledExecutorService, blockTime);
        } catch (org.web3j.protocol.core.filters.FilterException e) {
            log.warn("Got error on run method", e);
            log.warn("Attempt to rerun");
            ThreadUtil.safeSleep(ATTEMPT_TO_RECREATE_FILTER_SECONDS * 1000);
            run(scheduledExecutorService, blockTime);
        }
    }
}
