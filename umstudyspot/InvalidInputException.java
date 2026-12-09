package umstudyspot;

/**
 * Custom exception class to handle invalid user input without crashing the program.
 */
public class InvalidInputException extends Exception {

    private static final long serialVersionUID = 1L;

    public InvalidInputException(String message) {
        super(message);
    }
}
