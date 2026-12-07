package exception;

public class InvalidImageOptionException extends StructureException {
    private static final String DEFAULT_STRING = "Invalid Image Option";
    public InvalidImageOptionException(String message, Throwable cause) {
        super(message, cause);
    }

    public InvalidImageOptionException(String message) {
        super(message);
    }

    public InvalidImageOptionException() {
        super(DEFAULT_STRING);
    }

}
