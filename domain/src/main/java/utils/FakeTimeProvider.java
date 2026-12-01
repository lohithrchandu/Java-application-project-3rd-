package utils;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Supplies a controllable local date and time for predictable use in tests.
 */
public class FakeTimeProvider implements TimeProvider {
    private LocalDateTime currentTime;

    /**
     * Creates a fake time provider starting at the given date and time.
     *
     * @param initialTime the initial date and time
     * @throws NullPointerException if initialTime is {@code null}
     */
    public FakeTimeProvider(LocalDateTime initialTime) {
        this.currentTime = Objects.requireNonNull(
                initialTime, "initialTime cannot be null");
    }

    /**
     * Gets the current date and time held by this provider.
     *
     * @return the current date and time
     */
    @Override
    public LocalDateTime now() {
        return currentTime;
    }

    /**
     * Sets the current date and time.
     *
     * @param time the new date and time
     * @throws NullPointerException if time is {@code null}
     */
    public void setTime(LocalDateTime time) {
        this.currentTime = Objects.requireNonNull(time, "time cannot be null");
    }

    /**
     * Advances the current date and time by the given number of minutes.
     *
     * @param minutes the number of minutes to advance, which may be negative
     */
    public void advanceMinutes(long minutes) {
        currentTime = currentTime.plusMinutes(minutes);
    }
}
