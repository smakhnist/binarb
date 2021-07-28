package com.aa.binarb.service.pancake;

import com.aa.binarb.service.pancake.dto.PancakeTokenResponse;

public interface PancakeService {
    PancakeTokenResponse token(String tokenId);
}
