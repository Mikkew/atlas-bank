package com.atlas.bank.atlas_bank.infrastructure.adapter.in.rest.controller;

import com.atlas.bank.atlas_bank.application.command.TransferMoneyCommand;
import com.atlas.bank.atlas_bank.application.port.in.GetTransactionByAccountUseCase;
import com.atlas.bank.atlas_bank.application.port.in.TransferMoneyUseCase;
import com.atlas.bank.atlas_bank.application.query.GetAccountStatementQuery;
import com.atlas.bank.atlas_bank.application.query.TransactionReadModel;
import com.atlas.bank.atlas_bank.domain.model.transaction.Transaction;
import com.atlas.bank.atlas_bank.infrastructure.adapter.in.rest.dto.request.TransferRequest;
import com.atlas.bank.atlas_bank.infrastructure.adapter.in.rest.dto.response.TransactionResponse;
import com.atlas.bank.atlas_bank.infrastructure.adapter.in.rest.mapper.TransactionMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
public class TransactionController {

	private final TransferMoneyUseCase transferMoneyUseCase;
    private final GetTransactionByAccountUseCase getTransactionByAccountUseCase;
    private final TransactionMapper transactionMapper;

    @GetMapping("/{id}/transactions")
    public ResponseEntity<List<TransactionReadModel>> getTransactions(@PathVariable Long id) {
        final GetAccountStatementQuery query = new GetAccountStatementQuery(id);

        final List<TransactionReadModel> responseList = getTransactionByAccountUseCase.getByAccountById(query);
        return ResponseEntity.ok(responseList);
    }

    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(@Valid @RequestBody TransferRequest request) {
        final Transaction transaction = transferMoneyUseCase.transfer(TransferMoneyCommand.builder()
                .fromId(request.getFromAccountId())
                .toId(request.getToAccountId())
                .amount(request.getAmount())
                .build());
        return ResponseEntity.ok(transactionMapper.toResponse(transaction));
    }
}
