package bd.edu.diu.stockpilot.demo;

import bd.edu.diu.stockpilot.domain.exception.InsufficientStockException;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.util.Scanner;

public final class StorageConsoleDemo {
    private StorageConsoleDemo() { }
    public static BigDecimal readQuantity(Scanner scanner) {
        while (scanner.hasNextLine()) {
            String input = scanner.nextLine().strip();
            try {
                return Checks.quantity(new BigDecimal(input));
            } catch (IllegalArgumentException | ArithmeticException error) {
                System.out.println("Invalid quantity: " + error.getMessage() + ". Enter a positive kg value.");
            }
        }
        throw new IllegalArgumentException("No valid quantity was entered");
    }
    public static void main(String[] args) {
        System.out.println("SYNTHETIC StorageConsoleDemo (no authentication/database/API)");
        DemoData data = new DemoData();
        System.out.println("Created farmer and trader: " + data.farmer.getRole() + ", " + data.trader.getRole());
        System.out.println("Product owner: " + data.batch.getOwner().getDisplayName());
        System.out.println("Available capacity kg: " + data.unit.getAvailableCapacityKg());
        boolean interactive = args.length > 0 && "--interactive".equals(args[0]);
        System.out.println(interactive ? "Enter kg to withdraw:" : "Scanner sample input: 400 kg");
        try (Scanner scanner = interactive ? new Scanner(System.in) : new Scanner("400\n")) {
            BigDecimal quantity = readQuantity(scanner);
            WithdrawalRequest request = data.withdrawal("console", quantity.toPlainString(), DemoData.day(3));
            data.inventory.release(DemoData.id("console-release"), request, data.staff, DemoData.day(3));
            System.out.println("Remaining kg: " + data.batch.getRemainingKg());
            System.out.println("Closed storage charge BDT: " + data.batch.getCharges().get(0).getAmount());
        } catch (InsufficientStockException error) {
            System.out.println("Withdrawal rejected: " + error.getMessage());
        } finally {
            // finally reports completion; exceptions are never silently discarded.
            System.out.println("Console operation completed.");
        }
    }
}

