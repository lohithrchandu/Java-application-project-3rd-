import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import utils.FakeTimeProvider;

class FakeTimeProviderTest {

    @Test
    void timeCanBeReadSetAndAdvanced() {
        LocalDateTime initialTime = LocalDateTime.of(2026, 11, 28, 10, 0);
        FakeTimeProvider timeProvider = new FakeTimeProvider(initialTime);

        assertEquals(initialTime, timeProvider.now());

        timeProvider.advanceMinutes(15);
        assertEquals(initialTime.plusMinutes(15), timeProvider.now());

        LocalDateTime resetTime = LocalDateTime.of(2026, 11, 28, 12, 0);
        timeProvider.setTime(resetTime);
        assertEquals(resetTime, timeProvider.now());
        assertThrows(NullPointerException.class,
                () -> timeProvider.setTime(null));
    }
}
