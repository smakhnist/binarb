package com.aa.binarb.domain;


import java.util.Date;

import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.spring.ApplicationContextProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;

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

    private PositionStatusChangeListener statusChangeListener;

    public void setStatusChangeListener(PositionStatusChangeListener statusChangeListener) {
        if (statusChangeListener != null){
            this.statusChangeListener = statusChangeListener;
        } else {
            throw new UnsupportedOperationException("You're trying define multiple statusChangeListeners per SwapPosition which isn't permitted!");
        }
    }

    public void setPositionStatus(PositionStatus positionStatus) {
        this.positionStatus = positionStatus;
        if (statusChangeListener != null){
            statusChangeListener.onStatusChange(this, ApplicationContextProvider.get().getBean(SwapPositionRepository.class));
        }
    }
}
