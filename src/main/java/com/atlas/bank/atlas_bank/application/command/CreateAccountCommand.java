package com.atlas.bank.atlas_bank.application.command;

import com.atlas.bank.atlas_bank.domain.model.account.AccountType;
import com.atlas.bank.atlas_bank.infrastructure.adapter.in.rest.dto.request.CreateAccountRequest;
import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record CreateAccountCommand(
        String accountNumber,
        String ownerName,
        String email,
        AccountType type,
        BigDecimal balance
) {
}
