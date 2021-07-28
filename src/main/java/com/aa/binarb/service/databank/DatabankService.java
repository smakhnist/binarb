package com.aa.binarb.service.databank;

import com.aa.binarb.service.databank.dto.DatabankQuote;

public interface DatabankService {
    DatabankQuote latest(String instrument);
}

