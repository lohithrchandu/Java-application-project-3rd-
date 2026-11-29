package utils;

import java.time.LocalDateTime;

/**
 * Supplies the current date and time from the system clock.
 */
public class SystemTimeProvider implements TimeProvider {

    /**
     * Creates a provider backed by the system clock.
     */
    public SystemTimeProvider() {
    }

    /**
     * Gets the current date and time from the system clock.
     *
     * @return the current system date and time
     */
    @Override
    public LocalDateTime now() {
        return LocalDateTime.now();
    }
}
