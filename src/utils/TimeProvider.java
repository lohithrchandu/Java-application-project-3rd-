package utils;

import java.time.LocalDateTime;

/**
 * Supplies the current local date and time.
 */
public interface TimeProvider {

    /**
     * Gets the current local date and time.
     *
     * @return the current local date and time
     */
    LocalDateTime now();
}
