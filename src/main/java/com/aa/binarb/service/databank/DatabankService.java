package com.aa.binarb.service.databank;

import com.aa.binarb.service.databank.dto.DatabankCurrentResponse;

public interface DatabankService {
    DatabankCurrentResponse current(String instrument);
}

