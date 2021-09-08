package com.aa.binarb.service.pancake;

import com.aa.binarb.service.pancake.dto.PancakeResponse;

public interface PancakeService {
    PancakeResponse price(String tokenId, String currency);
}
