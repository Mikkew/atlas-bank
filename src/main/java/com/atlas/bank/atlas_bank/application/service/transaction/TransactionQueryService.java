package com.atlas.bank.atlas_bank.application.service.transaction;

import com.atlas.bank.atlas_bank.application.port.in.GetTransactionByAccountUseCase;
import com.atlas.bank.atlas_bank.application.port.out.TransactionRepositoryPort;
import com.atlas.bank.atlas_bank.application.query.GetAccountStatementQuery;
import com.atlas.bank.atlas_bank.application.query.TransactionReadModel;
import com.atlas.bank.atlas_bank.domain.model.transaction.Transaction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TransactionQueryService implements GetTransactionByAccountUseCase {

    private final TransactionRepositoryPort transactionRepository;

    @Override
    public List<TransactionReadModel> getByAccountById(GetAccountStatementQuery query) {
        return transactionRepository
                .findBySourceAccountIdOrTargetAccountId(query.accountId(), query.accountId()).stream()
                .map(this::toReadModel).toList();
    }

    private TransactionReadModel toReadModel(Transaction transaction) {
        return TransactionReadModel.builder()
                .transactionId(transaction.getId())
                .type(transaction.getType().name())
                .sourceAccountId(transaction.getTargetAccountId())
                .targetAccountId(transaction.getSourceAccountId())
                .amount(transaction.getAmount())
                .fee(transaction.getFee())
                .status(transaction.getStatus().name())
                .createdAt(transaction.getCreatedAt())
                .build();
    }
}
