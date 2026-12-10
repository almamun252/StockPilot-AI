package bd.edu.diu.stockpilot;

import bd.edu.diu.stockpilot.demo.*;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class DemoExecutionTest {
    private interface DemoRunner { void run() throws IOException; }
    private String output(DemoRunner runner) throws IOException {
        PrintStream previous=System.out;
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try (PrintStream capture=new PrintStream(bytes,true,StandardCharsets.UTF_8)) {
            System.setOut(capture);
            runner.run();
        } finally {
            System.setOut(previous);
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }
    @Test void storageConsoleUsesActualOwnerAndWithdraws400() throws IOException {
        String text=output(()->StorageConsoleDemo.main(new String[0]));
        assertTrue(text.contains("Remaining kg: 600.000"));
        assertTrue(text.contains("1500.00"));
    }
    @Test void arrayDemoExecutesAllPolymorphicEquipment() throws IOException {
        String text=output(()->StoragePolymorphismDemo.main(new String[0]));
        assertTrue(text.contains("GENERAL"));
        assertTrue(text.contains("COLD"));
        assertTrue(text.contains("REFRIGERATED"));
        assertTrue(text.contains("VENTILATED"));
        assertTrue(text.contains("BDT=700.00"));
    }
    @Test void billingDemoMatchesApprovedExampleAndIndependentUnitLifetime() throws IOException {
        String text=output(()->BillingConsoleDemo.main(new String[0]));
        assertTrue(text.contains("Invoice BDT=2100.00"));
        assertTrue(text.contains("outstanding=1100.00"));
        assertTrue(text.contains("Aggregation: detached unit still exists"));
    }
    @Test void scenarioDemoLabelsAllSyntheticResultsAndAiFailure() throws IOException {
        String text=output(()->ForecastConsoleDemo.main(new String[0]));
        assertTrue(text.contains("Loaded 3 SIMULATED file rows"));
        assertTrue(text.contains("PROVIDER_UNAVAILABLE"));
        assertTrue(text.contains("NOT live prices"));
    }
    @Test void exceptionDemoPreservesStockAndPerformsRealFileIo() throws IOException {
        String text=output(()->ExceptionAndFileDemo.main(new String[0]));
        assertTrue(text.contains("Expected rejection"));
        assertTrue(text.contains("remaining kg=1000.000"));
        assertTrue(text.contains("UTF-8 file round trip"));
    }
}

