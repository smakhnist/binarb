package com.aa.binarb.service.swap;

import java.util.UUID;
import java.util.concurrent.ThreadPoolExecutor;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.binance.BinanceDepositService;
import com.aa.binarb.service.binance.BinanceWithdrawalService;
import com.aa.binarb.service.binance.DepositStatus;
import com.aa.binarb.service.binance.DepositUpdateListener;
import com.aa.binarb.service.binance.WithdrawStatus;
import com.aa.binarb.service.binance.WithdrawUpdateListener;
import com.aa.binarb.service.binance.dto.DepositHistoryObject;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.BlockchainTransferService;
import com.aa.binarb.service.blockchain.price.service.BlockChainPriceService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.util.DecimalUtil;
import com.aa.binarb.util.ThreadUtil;
import com.aa.ira.notifier.TelegramSender;
import com.aa.ira.pure.execution.api.ExchangeRequest;
import com.aa.ira.pure.execution.api.ExchangeResponse;
import com.aa.ira.pure.execution.api.OrderSide;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import javax.annotation.PostConstruct;

@Service
@Conditional(StrategyType.BINANCE_EXIT_CONDITION.class)
@Slf4j
public class BinanceExitExecutionManager extends AbstractBinarbExecutionManager {
    @Value("${ira.pure.execution.binance.exchangeAcknowledgmentEndpoint}")
    private String exchangeAcknowledgmentEndpoint;

    @Value("${ira.pure.execution.binance.endpoint}")
    private String pureExecutionEndpoint;

    @Value("${binarb.exchange.thread.pool.size}")
    private int THREAD_POOL_SIZE;

    private final RestTemplate restTemplate;
    private ThreadPoolExecutor pureExecutionPool;

    public BinanceExitExecutionManager(RestTemplate restTemplate, SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository, BlockchainSwapService blockchainSwapService, HealthMonitor healthMonitor,
                                       AuditService auditService, DatabankService databankService, PnlAndSpreadCalculator pnlAndSpreadCalculator, BlockChainPriceService blockChainPriceService) {
        super(pnlAndSpreadCalculator, swapPositionRepository, swapTransactionRepository, blockchainSwapService, healthMonitor, databankService, auditService, blockChainPriceService);
        this.restTemplate = restTemplate;
    }

    @PostConstruct
    private void postConstruct() {
        this.pureExecutionPool = ThreadUtil.newFixedThreadPoolExposed(THREAD_POOL_SIZE);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        // todo: here is immediate close strategy, add another types (arbitrage spread, trailing stop)
        return position.getPositionStatus() == PositionStatus.BINANCE_DEPOSIT_DONE;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, double sizeMultiplier) {
        return super.openPosition(instrument, entryPriceRecord, sizeMultiplier, new BinanceExitPositionStatusChangeListener());
    }

    @Override
    protected double getExitDiffPercentByDex(String dexName) {
        return 0.0;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        if (position.getPositionStatus() != PositionStatus.BINANCE_DEPOSIT_DONE &&
                position.getPositionStatus() != PositionStatus.BINANCE_EXCHANGE_FAILED) {
            throw new IllegalStateException("You're trying to close position for which did not complete the deposit on binance and not exchange failed");
        }
        position.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_INIT);
        swapPositionRepository.save(position);

        pureExecutionPool.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    fireBinanceExitTransaction(position, instrument);
                } catch (Throwable e) {
                    log.error("Error in fireBinanceExitTransaction:",  e);
                    position.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_FAILED);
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
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            if (positionStatus == PositionStatus.SWAP_PERFORMED) {
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPosition.setPositionStatus(PositionStatus.BINANCE_DEPOSIT_INIT);
                swapPositionRepository.save(swapPosition);

                double transferAmount = entryTransaction.getActualAmountOut();

                BinanceDepositService binanceDepositService = ApplicationContextProvider.get().getBean(BinanceDepositService.class);
                InstrumentRepository instrumentRepository = ApplicationContextProvider.get().getBean(InstrumentRepository.class);
                Instrument instr = instrumentRepository.getById(swapPosition.getInstrumentId());

                SwapTransaction binanceTransferTransaction = binanceDepositService.deposit(swapPosition, instr, transferAmount);

                swapPosition.setBinanceDepositTransactionId(binanceTransferTransaction.getId());

                swapPositionRepository.save(swapPosition);
            }
            else if (positionStatus == PositionStatus.BINANCE_DEPOSIT_DONE) {
                SwapTransaction binanceDepositTransaction = swapTransactionRepository.getById(swapPosition.getBinanceDepositTransactionId());
                swapPosition.setTotalEntryFeeUsd(swapPosition.getTotalEntryFeeUsd() + binanceDepositTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
                sendTG(String.format("Deposit complete for %s", swapPosition.getInstrument()));
            }
            else if (positionStatus == PositionStatus.BINANCE_EXCHANGE_DONE) {
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPosition.setTotalExitFeeUsd(PositionPnlCalculatorUtil.calculateBinanceCexFeeUsd(swapPosition, 0.075));
                swapPositionRepository.save(swapPosition);

                submitWithdrawalRequest(swapPosition, swapPositionRepository);
            } else if (positionStatus == PositionStatus.BINANCE_WITHDRAW_DONE) {
                Double quoteCurrencyPriceForPair = PositionPnlCalculatorUtil.getQuoteCurrencyPriceForPair(swapPosition.getInstrument());
                double withdrawalFee = quoteCurrencyPriceForPair != null ? swapPosition.getBinanceWithdrawHistoryObject().getTransactionFee() * quoteCurrencyPriceForPair : 0.0;
                swapPosition.setTotalExitFeeUsd(swapPosition.getTotalExitFeeUsd() + withdrawalFee);

                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
                sendTG(String.format("Withdraw complete for %s", swapPosition.getInstrument()));
            }
        }

        private void sendTG(String message) {
            String telegramChannel = ApplicationContextProvider.get().getEnvironment().getProperty("binarb.telegram.receiver.channel");
            if (StringUtils.isNotEmpty(telegramChannel)) {
                TelegramSender telegramSender = ApplicationContextProvider.get().getBean(TelegramSender.class);
                telegramSender.sendMessageAsync(telegramChannel, message);
            } else {
                log.warn("Telegram channel for notifications isn't defined");
            }
        }

        private void submitWithdrawalRequest(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
            BinanceWithdrawalService binanceWithdrawalService = ApplicationContextProvider.get().getBean(BinanceWithdrawalService.class);
            double amountOut = exitTransaction.getActualAmountOut();
            String quoteCurrency = Instrument.getQuoteCurrency(swapPosition.getInstrument());

            swapPosition.setPositionStatus(PositionStatus.BINANCE_WITHDRAW_INIT);
            swapPositionRepository.save(swapPosition);



            String withdrawalInitId = binanceWithdrawalService.withdraw(UUID.randomUUID().toString(), quoteCurrency, amountOut,
                    new WithdrawUpdateListener() {
                        @Override
                        public void onUpdate(WithdrawStatus status, WithdrawHistoryObject withdrawHistoryObject) {
                            switch (status){
                                case COMPLETED:
                                    swapPosition.setBinanceWithdrawHistoryObject(withdrawHistoryObject);
                                    swapPositionRepository.save(swapPosition);
                                    swapPosition.setPositionStatus(PositionStatus.BINANCE_WITHDRAW_DONE);
                                    break;
                                case CANCELLED:
                                case REJECTED:
                                case FAILURE:
                                    swapPosition.setBinanceWithdrawHistoryObject(withdrawHistoryObject);
                                    swapPositionRepository.save(swapPosition);
                                    swapPosition.setPositionStatus(PositionStatus.BINANCE_WITHDRAW_FAILED);
                                    break;
                                default:
                                    // skip as not important
                            }
                        }
                    });
            log.info("Binance withdrawalInitId {} for {} of size {} has been submitted", withdrawalInitId, quoteCurrency, amountOut);
        }
    }

    private void fireBinanceExitTransaction(SwapPosition swapPosition, Instrument instrument) {
        SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());

        double quantity = DecimalUtil.floor(entryTransaction.getActualAmountOut(), instrument.getBinanceExchangeStepSize());

        SwapTransaction binanceExitOrderTransaction = new SwapTransaction(quantity,null, TransactionType.BINANCE_CEX_EXECUTION,
                swapPosition.getInstrument());
        binanceExitOrderTransaction.setPositionId(swapPosition.getId());
        swapTransactionRepository.save(binanceExitOrderTransaction); // need save cause using id below in ExchangeRequest.builder()

        ExchangeRequest exchangeRequest = ExchangeRequest.builder()
                .requestId(binanceExitOrderTransaction.getId())
                .instrument(swapPosition.getInstrument())
                .quantity(quantity)
                .side(OrderSide.SELL)
                .responseEndpoint(exchangeAcknowledgmentEndpoint)
                .build();
        binanceExitOrderTransaction.setBinanceExchangeRequest(exchangeRequest);
        swapTransactionRepository.save(binanceExitOrderTransaction);

        swapPosition.setExitTransactionId(binanceExitOrderTransaction.getId());
        swapPositionRepository.save(swapPosition);

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Content-Type", "application/json");
            HttpEntity<ExchangeRequest> request = new HttpEntity<>(exchangeRequest, headers);

            String orderId = restTemplate.postForObject(pureExecutionEndpoint, request, String.class);
            ExchangeResponse immediateExchangeResponse = ExchangeResponse.builder().orderId(orderId).build();
            binanceExitOrderTransaction.setStatus(TransactionStatus.IN_PROGRESS);
            binanceExitOrderTransaction.setBinanceExchangeResponse(immediateExchangeResponse);
        } catch (Exception e) {
            binanceExitOrderTransaction.setStatus(TransactionStatus.INTERNAL_ERROR);
            binanceExitOrderTransaction.setErrorReason(e.getMessage());
            swapPosition.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_FAILED);
        } finally {
            swapTransactionRepository.save(binanceExitOrderTransaction);
        }
    }
}
