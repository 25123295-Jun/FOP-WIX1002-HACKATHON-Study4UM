package umstudyspot;

/**
 * Custom exception thrown when the AI service fails due to missing config.txt,
 * unconfigured/placeholder API key, network error, or non-200 HTTP response.
 */
public class AIServiceException extends Exception {

    public AIServiceException(String message) {
        super(message);
    }

    public AIServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
