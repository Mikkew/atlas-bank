package com.atlas.bank.atlas_bank.infrastructure.adapter.out.persistence.mapper;

import java.util.List;

public abstract class AbstractPersistenceMapper<Domain, Entity> {
	
	public abstract Domain toDomain(Entity entity);
	public abstract Entity toEntity(Domain domain);
	
	public List<Domain> toDomain(List<Entity> entities) {
		return entities.stream().map(this::toDomain).toList();
	}
	
	public List<Entity> toEntity(List<Domain> domains) {
		return domains.stream().map(this::toEntity).toList();
	}
}
