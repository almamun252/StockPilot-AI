package bd.edu.diu.stockpilot.demo;

import bd.edu.diu.stockpilot.domain.exception.InsufficientStockException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

public final class ExceptionAndFileDemo {
    private ExceptionAndFileDemo() { }
    public static void main(String[] args) throws IOException {
        System.out.println("SYNTHETIC ExceptionAndFileDemo");
        DemoData data = new DemoData();
        String message;
        try {
            data.inventory.release(DemoData.id("too-large-release"), data.withdrawal("excess", "1001", DemoData.day(1)), data.staff, DemoData.day(1));
            throw new IllegalStateException("Excessive withdrawal should have failed");
        } catch (InsufficientStockException error) {
            message = "Expected rejection: " + error.getMessage() + "; remaining kg=" + data.batch.getRemainingKg();
            System.out.println(message);
        } finally {
            System.out.println("Exception demonstration finished; no silent catch.");
        }
        Path output = Path.of("target/demo-output/exception-summary.txt");
        Files.createDirectories(output.getParent());
        Files.writeString(output, message + System.lineSeparator(), StandardCharsets.UTF_8);
        System.out.println("UTF-8 file round trip: " + Files.readString(output, StandardCharsets.UTF_8).strip());
    }
}

