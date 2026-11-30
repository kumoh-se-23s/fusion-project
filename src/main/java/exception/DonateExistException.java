package exception;

import com.minihttp.packet.protocol.HttpStatus;

public class DonateExistException extends BusinessException{
    private static final String DEFAULT_MESSAGE = "Project's Donate is Exist";
    private static final HttpStatus DEFAULT_STATUS_CODE = HttpStatus.CONFLICT;
    public DonateExistException() {
        super(DEFAULT_STATUS_CODE, DEFAULT_MESSAGE);
    }
    public DonateExistException(Object message) {
        super(DEFAULT_STATUS_CODE, message);
    }
    public DonateExistException(HttpStatus httpStatus) {
        super(httpStatus, DEFAULT_MESSAGE);
    }
    public DonateExistException(HttpStatus httpStatus, Object message) {
        super(httpStatus, message);
    }
}

