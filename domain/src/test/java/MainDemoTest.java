import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class MainDemoTest {

    @Test
    void printsAllSevenScenarioHeadingsAndFinishesWithoutStackTraces() {
        String output = captureOutput();

        assertTrue(output.contains("=== 1. Normal order ==="));
        assertTrue(output.contains("=== 2. Fee strategy swap ==="));
        assertTrue(output.contains("=== 3. Allocation strategy swap ==="));
        assertTrue(output.contains("=== 4. Cancellation ==="));
        assertTrue(output.contains("=== 5. Partner goes offline ==="));
        assertTrue(output.contains("=== 6. Delays ==="));
        assertTrue(output.contains("=== 7. No partner available ==="));
        assertTrue(output.contains("Demo finished."));
        assertFalse(output.contains("Exception in thread"));
    }

    @Test
    void printsIdenticallyOnConsecutiveRuns() {
        assertEquals(captureOutput(), captureOutput());
    }

    @Test
    void allocationScenarioShowsThreeDifferentStrategyWinners() {
        String output = captureOutput();

        assertTrue(output.contains("Nearest chooses Partner A"));
        assertTrue(output.contains("Capacity-based chooses Partner B"));
        assertTrue(output.contains("Balanced scoring chooses Partner C"));
    }

    @Test
    void partnerOfflineScenarioShowsReplacementAndReturn() {
        String output = captureOutput();

        assertTrue(output.contains(
                "Partner A goes offline; the order moves to Partner B."));
        assertTrue(output.contains(
                "same order is active with that partner again."));
    }

    private String captureOutput() {
        PrintStream originalOutput = System.out;
        ByteArrayOutputStream outputBytes = new ByteArrayOutputStream();
        try (PrintStream capturedOutput = new PrintStream(
                outputBytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capturedOutput);
            Main.main(new String[0]);
            capturedOutput.flush();
            return outputBytes.toString(StandardCharsets.UTF_8);
        } finally {
            System.setOut(originalOutput);
        }
    }
}
