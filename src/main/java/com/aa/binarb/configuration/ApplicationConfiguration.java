package com.aa.binarb.configuration;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import com.aa.binarb.service.BinarbEngine;
import com.aa.binarb.service.dexserver.DexPriceServerImpl;
import com.aa.ira.notifier.TelegramSender;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.mapping.event.ValidatingMongoEventListener;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.client.RestTemplate;

@Configuration
@PropertySource(value = {"classpath:application-common.properties"})
@ComponentScan(basePackageClasses = {TelegramSender.class})
public class ApplicationConfiguration {
    @Value("${kafka.bootstrapAddress}")
    private String kafkaBootstrapServer;

    @Bean // fast impl of asynchronous RestTemplate
    public RestTemplate restTemplate() {
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(120000)
                .setConnectionRequestTimeout(120000)
                .setSocketTimeout(120000)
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

    // to support mongo validation
    @Bean
    public ValidatingMongoEventListener validatingMongoEventListener() {
        return new ValidatingMongoEventListener(validator());
    }
    @Bean
    public LocalValidatorFactoryBean validator() {
        return new LocalValidatorFactoryBean();
    }

    @Bean @ConditionalOnMissingBean(BuildProperties.class) // to support run via IDE
    BuildProperties buildProperties() {
        return new BuildProperties(new Properties());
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

    // to support spring scheduler
    @ConditionalOnProperty(value = "binarb.scheduling.enable", havingValue = "true", matchIfMissing = true)
    @Configuration
    @EnableScheduling
    public static class SchedulingConfiguration {
    }

    @EventListener(ApplicationReadyEvent.class)
    public void applicationReady(ApplicationReadyEvent event) {
        DexPriceServerImpl dexPriceServer = event.getApplicationContext().getBean(DexPriceServerImpl.class);
        dexPriceServer.start();

        BinarbEngine binarbEngine = event.getApplicationContext().getBean(BinarbEngine.class);
        binarbEngine.start();
    }
}
