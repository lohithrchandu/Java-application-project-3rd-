package exceptions;

/**
 * Thrown when an order id is not registered with the order service.
 */
public class OrderNotFoundException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     *
     * @param message the exception message
     */
    public OrderNotFoundException(String message) {
        super(message);
    }
}
