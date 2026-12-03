package side.scratch.mls;

public class MlsException extends RuntimeException {
    public MlsException(String message) {
        super(message);
    }

    public MlsException(String message, Exception cause) {
        super(message, cause);
    }
}
