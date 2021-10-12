package com.aa.binarb.controller.mapper;

import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.dto.SwapTransactionDto;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface DtoMapper {
    SwapTransactionDto toDto(SwapTransaction swapTransaction);

    @Mapping(target = "exitTransaction", ignore = true)
    @Mapping(target = "entryTransaction", ignore = true)
    SwapPositionDto toDto(SwapPosition swapPosition);
}
