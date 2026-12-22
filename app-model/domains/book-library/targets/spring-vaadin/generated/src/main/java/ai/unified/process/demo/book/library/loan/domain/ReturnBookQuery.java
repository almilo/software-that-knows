package ai.unified.process.demo.book.library.loan.domain;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
@Service
@Transactional(readOnly = true)
public class ReturnBookQuery {

	private final ReturnBookRepository repository;

	public ReturnBookQuery(ReturnBookRepository repository) {
		this.repository = repository;
	}

	public List<ActiveLoan> list(int offset, int limit, ReturnBookFilter filter) {
		return repository.findAll(filter, offset, limit);
	}

	public int count(ReturnBookFilter filter) {
		return repository.count(filter);
	}

}
