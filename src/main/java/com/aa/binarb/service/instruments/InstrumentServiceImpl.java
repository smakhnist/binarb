package com.aa.binarb.service.instruments;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.repository.SubscribeInstrumentRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.swap.StrategiesFactory;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InstrumentServiceImpl implements InstrumentService{

    @Value("${dexrt.instruments.endpoint}")
    private String DEXRT_INSTRUMENTS_ENDPOINT;

    private final SubscribeInstrumentRepository subscribeInstrumentRepository;
    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final List<Instrument> instruments;
    private final Map<String, Instrument> instrumentIdToInstrument = new HashMap<>();
    private final List<SubscribeInstrument> subscribeInstruments;
    private final Environment environment;
    private final ApplicationContext context;
    private final RestCaller restCaller;

    @PostConstruct
    private void postConstruct() {
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        List<Map<String, Object>> instrumentsListMap = restCaller.callForObject(DEXRT_INSTRUMENTS_ENDPOINT, HttpMethod.GET, Map.of(), List.class);
        List<StrategyType> strategyTypes = StrategyType.getStrategyTypes(environment);
        instruments.addAll(OBJECT_MAPPER.convertValue(instrumentsListMap, new TypeReference<>() {}));
        instruments.forEach(instrument -> instrumentIdToInstrument.put(instrument.getId(), instrument));

        instruments.removeIf(instrument -> !isAllowPairInFilters(instrument.getPair(), strategyTypes));

        subscribeInstruments.addAll(subscribeInstrumentRepository.findAll());
        subscribeInstruments.removeIf(instrument -> !isAllowPairInFilters(instrument.getPair(), strategyTypes));
    }

    private boolean isAllowPairInFilters(String pair, List<StrategyType> strategyTypes) {
        return strategyTypes.stream().anyMatch(strategyType -> StrategiesFactory.getStrategy(context, strategyType).isAllowPair(pair));
    }

    @Override
    public List<Instrument> getByIds(List<String> instrumentIds) {
        List<Instrument> result = new ArrayList<>();
        instrumentIds.forEach(instrumentId -> result.add(instrumentIdToInstrument.get(instrumentId)));
        return result;
    }

    @Override
    public Instrument getById(String instrumentId) {
        return instrumentIdToInstrument.get(instrumentId);
    }

    @Override
    public List<Instrument> getInstruments() {
        return instruments;
    }

    public List<String> getSubscribePairs() {
        return subscribeInstruments.stream().map(SubscribeInstrument::getPair).collect(Collectors.toList());
    }
}
