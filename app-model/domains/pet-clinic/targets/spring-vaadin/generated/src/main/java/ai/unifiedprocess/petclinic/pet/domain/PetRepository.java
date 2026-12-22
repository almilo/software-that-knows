package ai.unifiedprocess.petclinic.pet.domain;

import org.jooq.DSLContext;
import org.jooq.Record1;
import org.jooq.SelectField;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static ai.unifiedprocess.demo.petclinic.database.Tables.PETS;
import static ai.unifiedprocess.demo.petclinic.database.Tables.TYPES;
import static org.jooq.Records.mapping;
import static org.jooq.impl.DSL.row;

// Generated from the knowledge model by PageGenerator. Do not change it here.
@Repository
@Transactional(readOnly = true)
public class PetRepository {

	private final DSLContext ctx;

	public PetRepository(DSLContext ctx) {
		this.ctx = ctx;
	}

	public Optional<Pet> findById(Integer id) {
		return ctx.select(pet()).from(PETS.join(TYPES).on(PETS.TYPE_ID.eq(TYPES.ID))).where(PETS.ID.eq(id)).fetchOptional(Record1::value1);
	}

	public List<Pet> findByOwner(Integer ownerId) {
		return ctx.select(pet())
			.from(PETS.join(TYPES).on(PETS.TYPE_ID.eq(TYPES.ID)))
			.where(PETS.OWNER_ID.eq(ownerId))
			.orderBy(PETS.NAME.collate("und-x-icu"), PETS.ID)
			.fetch(Record1::value1);
	}

	public List<PetType> findAllTypes() {
		return ctx.select(TYPES.ID, TYPES.NAME)
			.from(TYPES)
			.orderBy(TYPES.NAME.collate("und-x-icu"))
			.fetch(mapping(PetType::new));
	}

	public boolean isNameTaken(String name, Integer ownerId) {
		return ctx.fetchExists(PETS, PETS.OWNER_ID.eq(ownerId).and(PETS.NAME.equalIgnoreCase(name)));
	}

	// Empty when the unique index of the database refuses the row: another person stored the same value after the
	// form checked it. The insert has a savepoint, so the transaction around it stays usable.
	@Transactional
	public Optional<Integer> insert(Pet pet) {
		try {
			return Optional.of(ctx.transactionResult(savepoint -> savepoint.dsl()
				.insertInto(PETS)
				.set(PETS.NAME, pet.name())
				.set(PETS.BIRTH_DATE, pet.birthDate())
				.set(PETS.TYPE_ID, pet.type().id())
				.set(PETS.OWNER_ID, pet.ownerId())
				.returningResult(PETS.ID)
				.fetchSingle(Record1::value1)));
		}
		catch (DuplicateKeyException e) {
			return Optional.empty();
		}
	}

	private static SelectField<Pet> pet() {
		return row(PETS.ID, PETS.NAME, PETS.BIRTH_DATE, row(TYPES.ID, TYPES.NAME).mapping(PetType::new), PETS.OWNER_ID).mapping(Pet::new);
	}

}
