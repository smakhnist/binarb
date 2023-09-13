package com.aa.binarb.service.swap.strategies;

import java.util.concurrent.ThreadPoolExecutor;
import javax.annotation.PostConstruct;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.service.blockchain.GasEstimator;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.instruments.instrumentsFilter.BinanceExitInstrumentsFilter;
import com.aa.binarb.service.swap.BinanceExchangeManager;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.PositionPnlCalculatorUtil;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.binance.BinanceDepositService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.util.ThreadUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class BinanceExitStrategy extends AbstractBinanceExitStrategy {
    @Value("${binarb.exchange.thread.pool.size}")
    private int THREAD_POOL_SIZE;

    @ReloadableValue("${binarb.transactions.swap.gas.price}")
    private Double SWAP_GAS_PRICE;

    @ReloadableValue("${binarb.trading.use.multidex.after.profit.percent}")
    protected double MULTIDEX_AFTER_PROFIT_PERCENT;

    private final BinanceExchangeManager binanceExchangeManager;
    private ThreadPoolExecutor pureExecutionPool;

    public BinanceExitStrategy(SwapPositionRepository swapPositionRepository,
                               SwapTransactionRepository swapTransactionRepository,
                               BlockchainSwapService blockchainSwapService,
                               QuoteCurrencyHelper quoteCurrencyHelper,
                               HealthMonitor healthMonitor,
                               DexRTMultidexService dexRTMultidexService,
                               BinanceExitInstrumentsFilter binanceExitInstrumentsFilter,
                               AuditService auditService,
                               DexRTService dexRTService,
                               BinanceExchangeManager binanceExchangeManager,
                               GasEstimator gasEstimator) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, binanceExitInstrumentsFilter, auditService, dexRTService, gasEstimator, StrategyType.BINANCE_EXIT);
        this.binanceExchangeManager = binanceExchangeManager;
    }

    @PostConstruct
    private void postConstruct() {
        this.pureExecutionPool = ThreadUtil.newFixedThreadPoolExposed(THREAD_POOL_SIZE);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getBinanceExchangeStatus() == BinanceExchangeStatus.CLOSE_DONE;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {
        return super.openPosition(instrument, entryPriceRecord, checkEntryPositionResponse, new BinanceExitPositionStatusChangeListener());
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        if (position.getBinanceExchangeStatus() != BinanceExchangeStatus.DEPOSIT_DONE &&
                position.getBinanceExchangeStatus() != BinanceExchangeStatus.EXCHANGE_FAILED) {
            throw new IllegalStateException("You're trying to close position for which did not complete the deposit on binance and not exchange failed");
        }
        position.setBinanceExchangeStatus(BinanceExchangeStatus.EXCHANGE_INIT);
        swapPositionRepository.save(position);

        pureExecutionPool.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    binanceExchangeManager.fireBinanceExitTransaction(position, instrument);
                } catch (Throwable e) {
                    log.error("Error in fireBinanceExitTransaction:",  e);
                    position.setBinanceExchangeStatus(BinanceExchangeStatus.EXCHANGE_FAILED);
                } finally {
                    swapPositionRepository.save(position);
                }
            }
        });
    }

    private static class BinanceExitPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 5407613927128154587L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            PositionStatus positionStatus = swapPosition.getPositionStatus();
            BinanceExchangeStatus binanceExchangeStatus = swapPosition.getBinanceExchangeStatus();
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            if (positionStatus == PositionStatus.SWAP_PERFORMED) {
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.DEPOSIT_INIT);
                swapPositionRepository.save(swapPosition);

                double transferAmount = entryTransaction.getActualAmountOut();

                BinanceDepositService binanceDepositService = ApplicationContextProvider.get().getBean(BinanceDepositService.class);
                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instr = instrumentService.getById(swapPosition.getInstrumentId());

                SwapTransaction binanceTransferTransaction = binanceDepositService.deposit(swapPosition, instr, transferAmount);

                swapPosition.setBinanceDepositTransactionId(binanceTransferTransaction.getId());

                swapPositionRepository.save(swapPosition);
            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.DEPOSIT_DONE) {
                SwapTransaction binanceDepositTransaction = swapTransactionRepository.getById(swapPosition.getBinanceDepositTransactionId());
                swapPosition.setTotalEntryFeeUsd(swapPosition.getTotalEntryFeeUsd() + binanceDepositTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
                sendTG(String.format("Deposit complete for %s", swapPosition.getInstrument()));
            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.EXCHANGE_DONE) {
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPosition.setTotalExitFeeUsd(PositionPnlCalculatorUtil.calculateBinanceCexFeeUsd(swapPosition, 0.075));
                swapPositionRepository.save(swapPosition);

                submitWithdrawalRequest(swapPosition, swapPositionRepository);
            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.WITHDRAW_DONE && positionStatus != PositionStatus.FINISHED) {
                handleWithdraw(swapPosition, swapPositionRepository, swapTransactionRepository);
            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.DEPOSIT_BNB_DONE && positionStatus != PositionStatus.FINISHED) {
                handleDepositBnbToContract(swapPosition, swapPositionRepository, swapTransactionRepository);
            }
        }
    }
}
