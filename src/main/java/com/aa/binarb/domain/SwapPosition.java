package com.aa.binarb.domain;


import java.util.Date;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.aa.binarb.domain.transaction.SwapTransaction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.logging.log4j.util.Supplier;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SwapPosition {
    @Id
    private String id;

    @CreatedDate
    private Date createdDate;

    private PositionStatus positionStatus;

    private String entryTransactionId;
    private String exitTransactionId;

    private String instrument;
    private String tokenFrom;
    private String tokenTo;

    private PriceRecord entryPriceRecord;
    private PriceRecord exitPriceRecord;


    @Transient
    private SwapTransaction entryTransaction;

    @Transient
    private SwapTransaction exitTransaction;

    @Transient
    private BiConsumer<SwapPosition, PositionStatus> statusChangeListener;

    public void setPositionStatus(PositionStatus positionStatus) {
        this.positionStatus = positionStatus;
        if (statusChangeListener != null){
            statusChangeListener.accept(this, positionStatus);
        }
    }
}
