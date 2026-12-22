package ai.unified.process.demo.book.library.loan.domain;

import java.time.LocalDateTime;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
public record ActiveLoan(long id, String title, String author, LocalDateTime borrowedAt) {
}
