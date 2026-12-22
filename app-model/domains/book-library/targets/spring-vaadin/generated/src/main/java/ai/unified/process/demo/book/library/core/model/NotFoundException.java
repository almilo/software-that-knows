package ai.unified.process.demo.book.library.core.model;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
// The target does not exist for the account: not readable by it, or not in the state of the action.
public class NotFoundException extends RuntimeException {

	private final String text;

	public NotFoundException(String message) {
		super(message);
		this.text = message;
	}

	@Override
	public String getMessage() {
		return text;
	}

}
