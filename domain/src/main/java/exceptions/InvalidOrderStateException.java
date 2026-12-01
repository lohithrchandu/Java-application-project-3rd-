package exceptions;

/**
 * Thrown when an order cannot make a requested lifecycle transition.
 */
public class InvalidOrderStateException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     *
     * @param message the exception message
     */
    public InvalidOrderStateException(String message) {
        super(message);
    }
}
