package bd.edu.diu.stockpilot.demo;

import java.io.IOException;

public final class RunAllDemos {
    private RunAllDemos() { }
    public static void main(String[] args) throws IOException {
        StorageConsoleDemo.main(new String[0]);
        StoragePolymorphismDemo.main(new String[0]);
        BillingConsoleDemo.main(new String[0]);
        ForecastConsoleDemo.main(new String[0]);
        ExceptionAndFileDemo.main(new String[0]);
    }
}

