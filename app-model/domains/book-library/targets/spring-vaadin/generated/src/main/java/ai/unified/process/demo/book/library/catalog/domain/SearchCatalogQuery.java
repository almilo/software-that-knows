package ai.unified.process.demo.book.library.catalog.domain;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
@Service
@Transactional(readOnly = true)
public class SearchCatalogQuery {

	private final SearchCatalogRepository repository;

	public SearchCatalogQuery(SearchCatalogRepository repository) {
		this.repository = repository;
	}

	public List<BookListItem> list(int offset, int limit, String searchTerm) {
		return repository.findAll(offset, limit, searchTerm);
	}

	public int count(String searchTerm) {
		return repository.count(searchTerm);
	}

}
