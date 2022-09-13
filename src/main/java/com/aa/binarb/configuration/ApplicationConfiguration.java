package com.aa.binarb.configuration;

import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.BinarbEngine;
import com.aa.binarb.service.blockchain.TokenInfoService;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.common.ntp.NtpException;
import com.aa.ira.notifier.TelegramSender;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.mapping.event.ValidatingMongoEventListener;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.client.RestTemplate;

import java.net.Authenticator;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Configuration
@PropertySource(value = {"classpath:application-common.properties"})
@ComponentScan(basePackageClasses = {TelegramSender.class})
@Slf4j
public class ApplicationConfiguration {
    static {
        // otherwise https proxy tunneling (for binance direct api) does not work!
        System.setProperty("jdk.http.auth.tunneling.disabledSchemes", "");
    }

    @Value("${kafka.bootstrapAddress}")
    private String kafkaBootstrapServer;

    @Autowired
    private Environment environment;

    @Bean(name = "restTemplate") // fast impl of asynchronous RestTemplate
    public RestTemplate restTemplate() {
        final int CONNECT_TIMEOUT = 5000;
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(CONNECT_TIMEOUT)
                .setConnectionRequestTimeout(CONNECT_TIMEOUT)
                .setSocketTimeout(CONNECT_TIMEOUT)
                .build();

        PoolingHttpClientConnectionManager poolingConnectionManager = new PoolingHttpClientConnectionManager();
        poolingConnectionManager.setMaxTotal(10);
        poolingConnectionManager.setDefaultMaxPerRoute(5);

        CloseableHttpClient httpClient = HttpClients.custom()
                .setDefaultRequestConfig(requestConfig)
                .setConnectionManager(poolingConnectionManager)
                .build();

        HttpComponentsClientHttpRequestFactory clientHttpRequestFactory = new HttpComponentsClientHttpRequestFactory();
        clientHttpRequestFactory.setHttpClient(httpClient);

        return new RestTemplateBuilder()
                .requestFactory(() -> clientHttpRequestFactory)
                .build();
    }

    @Bean("binanceDirectApiRestTemplate") // proxified RestTemplate supports local calling of Binance API
    public RestTemplate binanceDirectApiRestTemplate(RestTemplate restTemplate) {
        Boolean proxyEnabled = Objects.requireNonNull(environment.getProperty("binance.direct.api.proxy.enabled", Boolean.class));
        if (proxyEnabled) {
            String proxyIP = Objects.requireNonNull(environment.getProperty("binance.direct.api.proxy.ip"));
            Integer proxyPort = Objects.requireNonNull(environment.getProperty("binance.direct.api.proxy.port", Integer.class));
            Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(proxyIP, proxyPort));
            final String authUser = Objects.requireNonNull(environment.getProperty("binance.direct.api.proxy.username"));
            final String authPassword = Objects.requireNonNull(environment.getProperty("binance.direct.api.proxy.password"));
            Authenticator.setDefault(
                    new Authenticator() {
                        @Override
                        public PasswordAuthentication getPasswordAuthentication() {
                            return new PasswordAuthentication(authUser, authPassword.toCharArray());
                        }
                    }
            );
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setProxy(proxy);
            return new RestTemplate(requestFactory);
        } else {
            return restTemplate;
        }
    }

    // to support mongo validation
    @Bean
    public ValidatingMongoEventListener validatingMongoEventListener() {
        return new ValidatingMongoEventListener(validator());
    }
    @Bean
    public LocalValidatorFactoryBean validator() {
        return new LocalValidatorFactoryBean();
    }

    @ConditionalOnProperty(name = "binarb.kafka.enable", havingValue = "true", matchIfMissing = true)
    @Bean(name = "kafkaTemplate")
    public KafkaTemplate<String, ?> kafkaTemplate() {
        Map<String, Object> configProps = new HashMap<>();
        configProps.put(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaBootstrapServer);
        configProps.put(
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class);
        configProps.put(
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                JsonSerializer.class);
        ProducerFactory<String, ?> kafkaProducerFactory = new DefaultKafkaProducerFactory<>(configProps);
        return new KafkaTemplate<>(kafkaProducerFactory);
    }

    @Autowired
    void setMapKeyDotReplacement(MappingMongoConverter mappingMongoConverter) {
        mappingMongoConverter.setMapKeyDotReplacement("_DOT");
    }

    // to support spring scheduler
    @ConditionalOnProperty(value = "binarb.scheduling.enable", havingValue = "true", matchIfMissing = true)
    @Configuration
    @EnableScheduling
    public static class SchedulingConfiguration {
    }

    @EventListener(ApplicationReadyEvent.class)
    public void applicationReady(ApplicationReadyEvent event) throws NtpException {
        NtpDateProvider.initialize();

        // to bypass first mongo save operation latency we need to save/delete a collection record
        SwapPositionRepository swapPositionRepository = event.getApplicationContext().getBean(SwapPositionRepository.class);
        SwapTransactionRepository swapTransactionRepository = event.getApplicationContext().getBean(SwapTransactionRepository.class);
        Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                try {
                    initSwapPositionRepository(swapPositionRepository);
                    initSwapTransactionRepository(swapTransactionRepository);
                } catch (Throwable e) {
                    log.error("Error on singleThreadScheduledExecutor designated to give some dummy workload to mongo and prevent it goes in sleep mode", e);
                }
            }
        }, 0, 5, TimeUnit.MINUTES);

        preloadTokenInfo(event);

        BinarbEngine binarbEngine = event.getApplicationContext().getBean(BinarbEngine.class);
        binarbEngine.start();
    }

    private void preloadTokenInfo(ApplicationReadyEvent event) {
        InstrumentService instrumentService = event.getApplicationContext().getBean(InstrumentService.class);
        TokenInfoService tokenInfoService = event.getApplicationContext().getBean(TokenInfoService.class);

        tokenInfoService.preloadCache(instrumentService.getInstruments(), instrumentService.getSubscribePairs());
    }

    private void initSwapPositionRepository(SwapPositionRepository swapPositionRepository) {
        SwapPosition tempSwapPosition = SwapPosition.builder()
                .createdDate(new Date())
                .positionStatus(PositionStatus.FINISHED)
                .instrumentId("none")
                .instrument("none")
                .tokenFrom("none")
                .tokenTo("none")
                .entryPriceRecord(new PriceRecord())
                .build();
        swapPositionRepository.save(tempSwapPosition);
        swapPositionRepository.deleteById(tempSwapPosition.getId());
    }

    private void initSwapTransactionRepository(SwapTransactionRepository swapTransactionRepository) {
        SwapTransaction tempSwapTransaction = SwapTransaction.builder()
                .createdDate(new Date())
                .positionId("none")
                .instrumentName("none")
                .requestedAmountIn(0.0)
                .transactionType(TransactionType.EXIT)
                .status(TransactionStatus.FINISHED)
                .build();
        swapTransactionRepository.save(tempSwapTransaction);
        swapTransactionRepository.deleteById(tempSwapTransaction.getId());
    }
}
