package com.aa.binarb.repository;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
                addFieldsOperation(),
                buildLookup(),
                Aggregation.match(new Criteria()
                        .orOperator(
                                Criteria.where("exitTransactionId").exists(false),
                                Criteria.where("exitTransaction.status").ne(FINISHED)
                        ).andOperator(
                                Criteria.where("entryTransaction.status").nin(ERROR_STATUSES)
                        )
                ),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate"))
        );
        AggregationResults<SwapPosition> aggregate = mongoTemplate.aggregate(aggregation, SwapPosition.class, SwapPosition.class);
        return aggregate.getMappedResults();
    }

    @Override
    @Deprecated
    public List<SwapPosition> getClosedPositions() {
        Aggregation aggregation = Aggregation.newAggregation(
                addFieldsOperation(),
                buildLookup(),
                Aggregation.match(new Criteria()
                        .orOperator(
                                Criteria.where("exitTransaction.status").is(FINISHED),
                                Criteria.where("entryTransaction.status").in(ERROR_STATUSES)
                        )
                ),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate"))
        );
        AggregationResults<SwapPosition> aggregate = mongoTemplate.aggregate(aggregation, SwapPosition.class, SwapPosition.class);
        return aggregate.getMappedResults();
    }

    public Page<SwapPosition> getClosedPositions(Pageable pageable) {
        List<AggregationOperation> filterOperations = List.of(addFieldsOperation(),
                buildLookup(),
                Aggregation.match(new Criteria()
                        .orOperator(
                                Criteria.where("exitTransaction.status").is(FINISHED),
                                Criteria.where("entryTransaction.status").in(ERROR_STATUSES)
                        )
                ));
        AggregationResults<Long> countResult = mongoTemplate.aggregate(Aggregation.newAggregation(filterOperations), SwapPosition.class, Long.class);

        List<AggregationOperation> sortSkipLimitOperations = List.of(Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdDate")),
                Aggregation.skip((long) pageable.getPageNumber() * pageable.getPageSize()),
                Aggregation.limit(pageable.getPageSize()));

        List<AggregationOperation> lookupOperations = Stream.concat(filterOperations.stream(), sortSkipLimitOperations.stream()).collect(Collectors.toList());

        AggregationResults<SwapPosition> lookupResult = mongoTemplate.aggregate(Aggregation.newAggregation(lookupOperations), SwapPosition.class, SwapPosition.class);
        return new PageImpl<>(lookupResult.getMappedResults(), pageable, Objects.requireNonNull(countResult.getUniqueMappedResult()));
    }

    private AddFieldsOperation addFieldsOperation() {
        return Aggregation.addFields().addField("exitTransactionOid").
                withValue(new Document("$toObjectId", "$exitTransactionId")).build();
    }

    private LookupOperation buildLookup() {
        return LookupOperation.newLookup()
                .from("swapTransaction")
                .localField("exitTransactionOid")
                .foreignField("_id")
                .as("exitTransaction");
    }
}
