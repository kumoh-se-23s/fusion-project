package exception;

import com.minihttp.packet.protocol.HttpStatus;

public class UnsupportedImageException extends BusinessException {
    private static final String DEFAULT_MESSAGE ="Unsupported Image";
    private static final HttpStatus DEFAULT_STATE_CODE = HttpStatus.BAD_REQUEST;

    public UnsupportedImageException() {
        super(DEFAULT_STATE_CODE, DEFAULT_MESSAGE);
    }
    public UnsupportedImageException(Object message) {
        super(DEFAULT_STATE_CODE, message);
    }
    public UnsupportedImageException(HttpStatus httpStatus) {
        super(httpStatus, DEFAULT_MESSAGE);
    }
    public UnsupportedImageException(HttpStatus httpStatus, Object message) {
        super(httpStatus, message);
    }
}
