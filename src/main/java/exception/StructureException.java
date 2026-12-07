package exception;

public abstract class StructureException extends AppException {
    private static final String DEFAULT_MESSAGE = "Unsupported Structure Exception";
    public StructureException(String message, Throwable cause) {
        super(message, cause);
    }

    public StructureException(String message) {
        super(message);
    }

    public StructureException() {
        super(DEFAULT_MESSAGE);
    }
}
