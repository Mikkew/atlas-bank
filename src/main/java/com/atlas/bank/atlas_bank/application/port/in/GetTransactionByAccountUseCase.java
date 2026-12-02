package com.atlas.bank.atlas_bank.application.port.in;

import com.atlas.bank.atlas_bank.application.query.GetAccountStatementQuery;
import com.atlas.bank.atlas_bank.application.query.TransactionReadModel;

import java.util.List;

public interface GetTransactionByAccountUseCase {

    List<TransactionReadModel> getByAccountById(GetAccountStatementQuery query);
}
