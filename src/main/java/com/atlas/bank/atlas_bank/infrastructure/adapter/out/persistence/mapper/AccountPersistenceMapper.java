package com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.mapper;

import com.atlas.bank.atlas_bank.domain.model.account.Account;
import com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.entity.AccountJpaEntity;
import com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.entity.embeddable.Email;
import com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.entity.embeddable.Money;
import org.springframework.stereotype.Component;

@Component
public class AccountPersistenceMapper extends AbstractPersistenceMapper<Account, AccountJpaEntity> {

    @Override
    public Account toDomain(AccountJpaEntity entity) {
        return entity == null ? null : Account.builder()
                .id(entity.getId())
                .accountNumber(entity.getAccountNumber())
                .ownerName(entity.getOwnerName())
                .email(entity.getEmail() == null ? null
                        : com.atlas.bank.atlas_bank.domain.model.shared.Email.of(entity.getEmail().getValue()))
                .type(entity.getType())
                .balance(entity.getBalance() == null ? null
                        : com.atlas.bank.atlas_bank.domain.model.shared.Money.of(
                                entity.getBalance().getAmount(), entity.getBalance().getCurrency()))
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .customerId(entity.getCustomerId())
                .build();
    }

    @Override
    public AccountJpaEntity toEntity(Account account) {
        return account == null ? null : AccountJpaEntity.builder()
                .id(account.getId())
                .accountNumber(account.getAccountNumber())
                .ownerName(account.getOwnerName())
                .email(account.getEmail() == null ? null : Email.of(account.getEmail().getValue()))
                .type(account.getType())
                .balance(account.getBalance() == null ? null
                        : Money.of(account.getBalance().getAmount(), account.getBalance().getCurrency()))
                .status(account.getStatus())
                .createdAt(account.getCreatedAt())
                .customerId(account.getCustomerId())
                .build();
    }
}
