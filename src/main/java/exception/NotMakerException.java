package exception;

import com.minihttp.packet.protocol.HttpStatus;

public class NotMakerException extends BusinessException{
    private static final String DEFAULT_MESSAGE = "User is Not Maker";
    private static final HttpStatus DEFAULT_STATUS_CODE = HttpStatus.BAD_REQUEST;
    public NotMakerException() {
        super(DEFAULT_STATUS_CODE, DEFAULT_MESSAGE);
    }
    public NotMakerException(Object message) {
        super(DEFAULT_STATUS_CODE, message);
    }
    public NotMakerException(HttpStatus httpStatus) {
        super(httpStatus, DEFAULT_MESSAGE);
    }
    public NotMakerException(HttpStatus httpStatus, Object message) {
        super(httpStatus, message);
    }
}