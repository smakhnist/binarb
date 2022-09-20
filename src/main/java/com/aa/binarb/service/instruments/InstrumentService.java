package com.aa.binarb.service.instruments;

import com.aa.binarb.domain.Instrument;

import java.util.List;

public interface InstrumentService {
    List<Instrument> getByIds(List<String> instrumentIds);
    Instrument getById(String instrumentId);
    List<Instrument> getInstruments();
    List<String> getSubscribePairs();
}
