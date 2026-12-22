package ai.unified.process.demo.book.library.core.model;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
// The transaction of an action. The invariants of the model must hold after every action,
// also when actions run at the same time. The invariants that read other rows are checked by
// queries in the transaction; with the isolation SERIALIZABLE, PostgreSQL guarantees that
// the result is the same as if the actions ran one after the other, or it refuses one of
// them with a serialization failure (SQLSTATE 40001). That action runs again from the start.
@Component
public class Transactions {

	private static final int ATTEMPTS = 10;

	private final TransactionTemplate template;

	public Transactions(PlatformTransactionManager manager) {
		this.template = new TransactionTemplate(manager);
		this.template.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
	}

	public <T> T serializable(Supplier<T> action) {
		for (int attempt = 1;; attempt++) {
			try {
				return Objects.requireNonNull(template.execute(_ -> action.get()));
			}
			catch (RuntimeException e) {
				if (attempt == ATTEMPTS || !conflict(e)) {
					throw e;
				}
				pause(attempt);
			}
		}
	}

	// A serialization failure or a deadlock, at any depth of the causes.
	private static boolean conflict(Throwable e) {
		for (Throwable cause = e; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sql
					&& ("40001".equals(sql.getSQLState()) || "40P01".equals(sql.getSQLState()))) {
				return true;
			}
		}
		return false;
	}

	private static void pause(int attempt) {
		try {
			Thread.sleep(ThreadLocalRandom.current().nextLong(1, 5L * attempt + 1));
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while an action waited to run again", e);
		}
	}

}
