package ai.unified.process.demo.book.library.core.model;

// Generated from the knowledge model by JavaGenerator. Do not change it here.
// The action would break an invariant: its message says which. Nothing is changed.
public class ActionRefusedException extends RuntimeException {

	private final String text;

	public ActionRefusedException(String message) {
		super(message);
		this.text = message;
	}

	@Override
	public String getMessage() {
		return text;
	}

}
