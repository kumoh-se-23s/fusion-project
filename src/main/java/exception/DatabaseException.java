package exception;

public abstract class DatabaseException extends AppException{
    private static final String DEFAULT_MESSAGE = "Unsupported DataBase Exception";
    public DatabaseException(String message) {
        super(message);
    }

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }

    public DatabaseException() {
        super(DEFAULT_MESSAGE);
    }
}
