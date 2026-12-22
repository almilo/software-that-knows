package ai.unifiedprocess.petclinic.owner.domain;

import org.jooq.DSLContext;
import org.jooq.Record1;
import org.jooq.SelectField;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static ai.unifiedprocess.demo.petclinic.database.Tables.OWNERS;
import static ai.unifiedprocess.demo.petclinic.database.Tables.PETS;
import static org.jooq.Records.mapping;
import static org.jooq.impl.DSL.multiset;
import static org.jooq.impl.DSL.row;
import static org.jooq.impl.DSL.select;

// Generated from the knowledge model by PageGenerator. Do not change it here.
@Repository
@Transactional(readOnly = true)
public class OwnerRepository {

	private final DSLContext ctx;

	public OwnerRepository(DSLContext ctx) {
		this.ctx = ctx;
	}

	public Optional<Owner> findById(Integer id) {
		return ctx.select(owner()).from(OWNERS).where(OWNERS.ID.eq(id)).fetchOptional(Record1::value1);
	}

	// The rows that a search text finds; an empty text finds every row.
	public List<OwnerListing> findOwners(String text, int offset, int limit) {
		return ctx.select(owner(),
				multiset(select(PETS.NAME).from(PETS).where(PETS.OWNER_ID.eq(OWNERS.ID)).orderBy(PETS.NAME.collate("und-x-icu")))
					.convertFrom(values -> String.join(" ", values.getValues(PETS.NAME))))
			.from(OWNERS)
			.where(OWNERS.LAST_NAME.startsWithIgnoreCase(text))
			.orderBy(OWNERS.LAST_NAME.collate("und-x-icu"), OWNERS.FIRST_NAME.collate("und-x-icu"), OWNERS.ID)
			.offset(offset)
			.limit(limit)
			.fetch(mapping(OwnerListing::new));
	}

	public int findOwnersCount(String text) {
		return ctx.fetchCount(OWNERS, OWNERS.LAST_NAME.startsWithIgnoreCase(text));
	}

	@Transactional
	public Integer insert(Owner owner) {
		return ctx.insertInto(OWNERS)
			.set(OWNERS.FIRST_NAME, owner.firstName())
			.set(OWNERS.LAST_NAME, owner.lastName())
			.set(OWNERS.ADDRESS, owner.address())
			.set(OWNERS.CITY, owner.city())
			.set(OWNERS.TELEPHONE, owner.telephone())
			.returningResult(OWNERS.ID)
			.fetchSingle(Record1::value1);
	}

	private static SelectField<Owner> owner() {
		return row(OWNERS.ID, OWNERS.FIRST_NAME, OWNERS.LAST_NAME, OWNERS.ADDRESS, OWNERS.CITY, OWNERS.TELEPHONE).mapping(Owner::new);
	}

}
