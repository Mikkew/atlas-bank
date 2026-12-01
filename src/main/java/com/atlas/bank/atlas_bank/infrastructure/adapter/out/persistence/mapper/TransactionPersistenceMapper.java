package com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.mapper;

import com.atlas.bank.atlas_bank.domain.model.transaction.Transaction;
import com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.entity.TransactionJpaEntity;
import org.springframework.stereotype.Component;

@Component
public class TransactionPersistenceMapper extends AbstractPersistenceMapper<Transaction, TransactionJpaEntity> {

    @Override
    public Transaction toDomain(TransactionJpaEntity entity) {
        return entity == null ? null : Transaction.builder()
                .id(entity.getId())
                .type(entity.getType())
                .sourceAccountId(entity.getSourceAccountId())
                .targetAccountId(entity.getTargetAccountId())
                .amount(entity.getAmount())
                .fee(entity.getFee())
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    @Override
    public TransactionJpaEntity toEntity(Transaction transaction) {
        return transaction == null ? null : TransactionJpaEntity.builder()
                .id(transaction.getId())
                .type(transaction.getType())
                .sourceAccountId(transaction.getSourceAccountId())
                .targetAccountId(transaction.getTargetAccountId())
                .amount(transaction.getAmount())
                .fee(transaction.getFee())
                .status(transaction.getStatus())
                .createdAt(transaction.getCreatedAt())
                .build();
    }
}
