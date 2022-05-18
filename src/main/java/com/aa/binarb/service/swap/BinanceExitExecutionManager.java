package com.aa.binarb.service.swap;

import java.util.Objects;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.BlockchainTransferService;
import com.aa.binarb.service.blockchain.price.service.BlockChainPriceService;
import com.aa.binarb.service.databank.DatabankService;

import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.ira.pure.execution.api.ExchangeRequest;
import com.aa.ira.pure.execution.api.ExchangeResponse;
import com.aa.ira.pure.execution.api.OrderSide;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
@Conditional(StrategyType.BINANCE_EXIT_CONDITION.class)
public class BinanceExitExecutionManager extends AbstractBinarbExecutionManager {

    private final BlockchainTransferService blockchainTransferService;

    public BinanceExitExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository,
                                       SwapPositionCoreService swapPositionCoreService, BlockchainTransferService blockchainTransferService, BlockchainSwapService blockchainSwapService, HealthMonitor healthMonitor,
                                       AuditService auditService, DatabankService databankService, PnlAndSpreadCalculator pnlAndSpreadCalculator, BlockChainPriceService blockChainPriceService) {
        super(pnlAndSpreadCalculator, swapPositionRepository, swapPositionCoreService, swapTransactionRepository, blockchainSwapService, healthMonitor, databankService, auditService, blockChainPriceService);
        this.blockchainTransferService = blockchainTransferService;
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getPositionStatus() == PositionStatus.SWAP_PERFORMED;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        position.setPositionStatus(PositionStatus.BINANCE_DEPOSIT_INIT);
        position.setStatusChangeListener(new BinanceExitPositionStatusChangeListener());
        swapPositionRepository.save(position);

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());
        double transferAmount = entryTransaction.getActualAmountOut();
        SwapTransaction binanceTransferTransaction = blockchainTransferService.transfer(position.getId(), instrument.getPrimaryDexTokenId(), instrument.getBinanceBaseCoinTokenId(),
                instrument.getPair(), transferAmount, TransactionType.TRANSFER, new ChangePositionStatusTransactionHandler(PositionStatus.BINANCE_DEPOSIT_DONE, PositionStatus.BINANCE_DEPOSIT_FAILED));

        position.setBinanceDepositTransactionId(binanceTransferTransaction.getId());
        swapPositionRepository.save(position);
    }

    private static class BinanceExitPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 5407613927128154587L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            PositionStatus positionStatus = swapPosition.getPositionStatus();

            if (positionStatus == PositionStatus.BINANCE_DEPOSIT_DONE) {
                try {
                    swapPosition.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_INIT);
                    fireBinanceExitTransaction(swapPosition, swapPositionRepository);
                } catch (Exception e) {
                    swapPosition.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_FAILED);
                } finally {
                    swapPositionRepository.save(swapPosition);
                }
            } else if (positionStatus == PositionStatus.BINANCE_EXCHANGE_DONE) {
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }

        private void fireBinanceExitTransaction(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());

            String instrument = swapPosition.getInstrument();
            Double requestedAmountIn = entryTransaction.getActualAmountOut();
            SwapTransaction binanceExitOrderTransaction = new SwapTransaction(requestedAmountIn,null, TransactionType.BINANCE_CEX_EXECUTION,
                    instrument);
            swapTransactionRepository.save(binanceExitOrderTransaction); // need save case use id below in ExchangeRequest.builder()

            String exchangeAcknowledgmentEndpoint = ApplicationContextProvider.get().getEnvironment().getProperty("ira.pure.execution.binance.exchangeAcknowledgmentEndpoint");
            ExchangeRequest exchangeRequest = ExchangeRequest.builder()
                    .requestId(binanceExitOrderTransaction.getId())
                    .instrument(instrument)
                    .quantity(requestedAmountIn)
                    .side(OrderSide.SELL)
                    .responseEndpoint(exchangeAcknowledgmentEndpoint)
                            .build();
            binanceExitOrderTransaction.setBinanceExchangeRequest(exchangeRequest);
            swapTransactionRepository.save(binanceExitOrderTransaction);

            swapPosition.setExitTransactionId(binanceExitOrderTransaction.getId());
            swapPositionRepository.save(swapPosition);

            RestTemplate restTemplate = ApplicationContextProvider.get().getBean(RestTemplate.class);
            try {
                String pureExecutionEndpoint = Objects.requireNonNull(ApplicationContextProvider.get().getEnvironment().getProperty("ira.pure.execution.binance.endpoint"));
                String orderId = restTemplate.postForObject(pureExecutionEndpoint, exchangeRequest, String.class);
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
}
