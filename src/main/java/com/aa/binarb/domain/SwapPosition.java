package com.aa.binarb.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SwapPosition {
    @Id
    private String id;

    @CreatedDate
    private Date createdDate;

    private String entryTokenId;
    private String exitTokenId;

    private String entryTransactionId;
    private String exitTransactionId;

    private boolean isTest;

    @Transient
    private SwapTransaction entryTransaction;

    @Transient
    private SwapTransaction exitTransaction;
}
