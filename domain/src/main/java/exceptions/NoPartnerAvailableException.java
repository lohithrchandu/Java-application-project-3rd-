package exceptions;

/**
 * Thrown when no eligible delivery partner is available for an order.
 */
public class NoPartnerAvailableException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     *
     * @param message the exception message
     */
    public NoPartnerAvailableException(String message) {
        super(message);
    }
}
