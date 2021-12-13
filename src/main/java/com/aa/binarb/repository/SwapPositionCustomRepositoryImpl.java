package com.aa.binarb.repository;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.AddFieldsOperation;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.aggregation.LookupOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import static com.aa.binarb.domain.transaction.TransactionStatus.ERROR_STATUSES;
import static com.aa.binarb.domain.transaction.TransactionStatus.FINISHED;


@RequiredArgsConstructor
@Repository
public class SwapPositionCustomRepositoryImpl implements SwapPositionCustomRepository {
    private final MongoTemplate mongoTemplate;

    @Override
    public List<SwapPosition> getActivePositions() {
        Aggregation aggregation = Aggregation.newAggregation(
                buildLookup(),
                Aggregation.match(Criteria.where("positionStatus").nin(PositionStatus.FINISHED)),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate"))
        );
        AggregationResults<SwapPosition> aggregate = mongoTemplate.aggregate(aggregation, SwapPosition.class, SwapPosition.class);
        return aggregate.getMappedResults();
    }

    @Override
    @Deprecated
    public List<SwapPosition> getClosedPositions() {
        Aggregation aggregation = Aggregation.newAggregation(
                buildLookup(),
                Aggregation.match(Criteria.where("positionStatus").is(PositionStatus.FINISHED)),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate"))
        );
        AggregationResults<SwapPosition> aggregate = mongoTemplate.aggregate(aggregation, SwapPosition.class, SwapPosition.class);
        return aggregate.getMappedResults();
    }

    public Page<SwapPosition> getClosedPositions(Pageable pageable) {
        Criteria criteria = Criteria.where("positionStatus").is(PositionStatus.FINISHED);
        Query countQuery = new Query();
        countQuery.addCriteria(criteria);
        long count = mongoTemplate.count(countQuery, SwapPosition.class);

        Aggregation aggregation = Aggregation.newAggregation(
                buildLookup(),
                Aggregation.match(criteria),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate")),
                Aggregation.skip((long) pageable.getPageNumber() * pageable.getPageSize()),
                Aggregation.limit(pageable.getPageSize()));

        AggregationResults<SwapPosition> aggregate = mongoTemplate.aggregate(aggregation, SwapPosition.class, SwapPosition.class);

        return new PageImpl<>(aggregate.getMappedResults(), pageable, count);
    }

    private LookupOperation buildLookup() {
        return LookupOperation.newLookup()
                .from("swapTransaction")
                .localField("exitTransactionOid")
                .foreignField("_id")
                .as("exitTransaction");
    }
}
