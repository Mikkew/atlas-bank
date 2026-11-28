package com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.mapper;

import com.atlas.bank.atlas_bank.domain.model.customer.Customer;
import com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.entity.CustomerJpaEntity;
import com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.entity.embeddable.Email;
import org.springframework.stereotype.Component;

@Component
public class CustomerPersistenceMapper extends AbstractPersistenceMapper<Customer, CustomerJpaEntity> {

    @Override
    public Customer toDomain(CustomerJpaEntity entity) {
        return entity == null ? null : Customer.builder()
                .id(entity.getId())
                .name(entity.getName())
                .email(entity.getEmail() == null ? null
                        : com.atlas.bank.atlas_bank.domain.model.shared.Email.of(entity.getEmail().getValue()))
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    @Override
    public CustomerJpaEntity toEntity(Customer customer) {
        return customer == null ? null : CustomerJpaEntity.builder()
                .id(customer.getId())
                .name(customer.getName())
                .email(customer.getEmail() == null ? null : Email.of(customer.getEmail().getValue()))
                .status(customer.getStatus())
                .createdAt(customer.getCreatedAt())
                .build();
    }
}
