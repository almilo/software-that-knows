package ai.unified.process.demo.book.library.core.model;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
// A precondition of the action is false: an error, not a flow.
public class PreconditionFailedException extends RuntimeException {

	private final String text;

	public PreconditionFailedException(String message) {
		super(message);
		this.text = message;
	}

	@Override
	public String getMessage() {
		return text;
	}

}
