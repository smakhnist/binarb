package com.aa.binarb.controller.mapper;

import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.dto.SwapTransactionDto;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import org.mapstruct.Mapper;

@Mapper
public interface DtoMapper {
    SwapTransactionDto toDto(SwapTransaction swapTransaction);
    SwapPositionDto toDto(SwapPosition swapPosition);
}
