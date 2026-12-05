package kr.sqldcoach.coach;

/** Claude 호출이나 응답 해석이 실패했을 때 던진다. */
public class CoachException extends RuntimeException {

    public CoachException(String message) {
        super(message);
    }

    public CoachException(String message, Throwable cause) {
        super(message, cause);
    }
}
