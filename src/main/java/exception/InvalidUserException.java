package exception;

import com.minihttp.packet.protocol.HttpStatus;

public class InvalidUserException extends BusinessException {
    private static final String DEFAULT_MESSAGE ="Invalid User Info";
    private static final HttpStatus DEFAULT_STATE_CODE = HttpStatus.FORBIDDEN;

    /**
     * 기본 상태 코드(403)와 기본 메시지로 예외를 생성합니다.
     */
    public InvalidUserException() {
        super(DEFAULT_STATE_CODE, DEFAULT_MESSAGE);
    }

    /**
     * 기본 상태 코드(403)와 지정된 메시지로 예외를 생성합니다.
     *
     * @param message 예외 메시지
     */
    public InvalidUserException(Object message) {
        super(DEFAULT_STATE_CODE, message);
    }

    /**
     * 지정된 HTTP 상태 코드와 기본 메시지로 예외를 생성합니다.
     *
     * @param httpStatus HTTP 상태 코드
     */
    public InvalidUserException(HttpStatus httpStatus) {
        super(httpStatus, DEFAULT_MESSAGE);
    }

    /**
     * 지정된 HTTP 상태 코드와 메시지로 예외를 생성합니다.
     *
     * @param httpStatus HTTP 상태 코드
     * @param message    예외 메시지
     */
    public InvalidUserException(HttpStatus httpStatus, Object message) {
        super(httpStatus, message);
    }
}
