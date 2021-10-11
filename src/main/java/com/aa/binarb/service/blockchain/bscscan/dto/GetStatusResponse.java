package com.aa.binarb.service.blockchain.bscscan.dto;


import com.aa.binarb.domain.transaction.TransactionStatusApiResponse;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class GetStatusResponse implements TransactionStatusApiResponse {
    private String status;
    private String message;

    private GetStatusResult result;
}
