package ai.unifiedprocess.petclinic.visit.domain;

import org.jooq.DSLContext;
import org.jooq.Record1;
import org.jooq.SelectField;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static ai.unifiedprocess.demo.petclinic.database.Tables.VISITS;
import static org.jooq.impl.DSL.row;

// Generated from the knowledge model by PageGenerator. Do not change it here.
@Repository
@Transactional(readOnly = true)
public class VisitRepository {

	private final DSLContext ctx;

	public VisitRepository(DSLContext ctx) {
		this.ctx = ctx;
	}

	public List<Visit> findByPet(Integer petId) {
		return ctx.select(visit())
			.from(VISITS)
			.where(VISITS.PET_ID.eq(petId))
			.orderBy(VISITS.VISIT_DATE, VISITS.ID)
			.fetch(Record1::value1);
	}

	@Transactional
	public Integer insert(Visit visit) {
		return ctx.insertInto(VISITS)
			.set(VISITS.VISIT_DATE, visit.visitDate())
			.set(VISITS.DESCRIPTION, visit.description())
			.set(VISITS.PET_ID, visit.petId())
			.returningResult(VISITS.ID)
			.fetchSingle(Record1::value1);
	}

	private static SelectField<Visit> visit() {
		return row(VISITS.ID, VISITS.VISIT_DATE, VISITS.DESCRIPTION, VISITS.PET_ID).mapping(Visit::new);
	}

}
