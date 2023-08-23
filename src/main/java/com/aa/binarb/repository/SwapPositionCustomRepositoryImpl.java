package com.aa.binarb.repository;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.List;


@RequiredArgsConstructor
@Repository
public class SwapPositionCustomRepositoryImpl implements SwapPositionCustomRepository {
    private final MongoTemplate mongoTemplate;

    @Override
    public List<SwapPosition> getActivePositions() {
        Criteria criteria = new Criteria();
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(criteria.andOperator(
                        Criteria.where("positionStatus").nin(PositionStatus.FINISHED, PositionStatus.SWAP_ERROR),
                        Criteria.where("binanceExchangeStatus").nin(BinanceExchangeStatus.OPEN_FAILED)
                        )
                ),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate"))
        );
        AggregationResults<SwapPosition> aggregate = mongoTemplate.aggregate(aggregation, SwapPosition.class, SwapPosition.class);
        return aggregate.getMappedResults();
    }

    @Override
    public Page<SwapPosition> getClosedPositions(Pageable pageable) {
        Criteria criteria = Criteria.where("positionStatus").is(PositionStatus.FINISHED);
        Query countQuery = new Query();
        countQuery.addCriteria(criteria);
        long count = mongoTemplate.count(countQuery, SwapPosition.class);

        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate")),
                Aggregation.skip((long) pageable.getPageNumber() * pageable.getPageSize()),
                Aggregation.limit(pageable.getPageSize()));

        AggregationResults<SwapPosition> aggregate = mongoTemplate.aggregate(aggregation, SwapPosition.class, SwapPosition.class);

        return new PageImpl<>(aggregate.getMappedResults(), pageable, count);
    }


    @Override
    public Page<SwapPosition> getEntryErrorPositions(Pageable pageable) {
        Criteria criteriaOr = new Criteria();
        Criteria criteria = criteriaOr.orOperator(Criteria.where("positionStatus").in(PositionStatus.SWAP_ERROR),
                Criteria.where("binanceExchangeStatus").in(BinanceExchangeStatus.OPEN_FAILED));
        Query countQuery = new Query();
        countQuery.addCriteria(criteria);
        long count = mongoTemplate.count(countQuery, SwapPosition.class);
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate")),
                Aggregation.skip((long) pageable.getPageNumber() * pageable.getPageSize()),
                Aggregation.limit(pageable.getPageSize()));

        AggregationResults<SwapPosition> aggregate = mongoTemplate.aggregate(aggregation, SwapPosition.class, SwapPosition.class);
        return new PageImpl<>(aggregate.getMappedResults(), pageable, count);
    }
}
