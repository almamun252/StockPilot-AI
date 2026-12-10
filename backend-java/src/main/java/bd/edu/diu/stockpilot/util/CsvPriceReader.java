package bd.edu.diu.stockpilot.util;

import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.domain.market.MarketPriceRecord;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/** Small strict fixture format: unquoted fields, BDT/kg, no embedded commas. */
public final class CsvPriceReader {
    public List<MarketPriceRecord> read(Path file) throws IOException {
        if (Files.size(file) > 1048576) { throw new IOException("CSV exceeds 1 MiB limit"); }
        List<MarketPriceRecord> prices = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        // Basic I/O: try-with-resources closes the reader even if parsing fails.
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String header = reader.readLine();
            if (!"date,productId,market,priceBdtPerKg,provenance".equals(header)) {
                throw new IOException("Unexpected market fixture header");
            }
            String line;
            int row = 1;
            while ((line = reader.readLine()) != null) {
                row++;
                if (row > 10001) { throw new IOException("CSV exceeds 10000 data rows"); }
                String[] fields = line.split(",", -1);
                if (fields.length != 5) { throw new IOException("Expected five fields on row " + row); }
                try {
                    LocalDate date = LocalDate.parse(fields[0].strip());
                    String productId = Checks.id(fields[1]);
                    String market = normalizeMarketName(fields[2]);
                    BigDecimal price = new BigDecimal(fields[3].strip());
                    DataProvenance provenance = DataProvenance.valueOf(fields[4].strip());
                    String key = productId + "|" + market + "|" + date + "|" + provenance;
                    if (!keys.add(key)) { throw new IllegalArgumentException("Duplicate price record"); }
                    prices.add(new MarketPriceRecord(productId, market, date, price, provenance));
                } catch (IllegalArgumentException | ArithmeticException | java.time.DateTimeException error) {
                    throw new IOException("Invalid market fixture row " + row + ": " + error.getMessage(), error);
                }
            }
        }
        return List.copyOf(prices);
    }
    public static String normalizeMarketName(String market) {
        // String processing preserves a consistent comparison key for local fixtures.
        return Checks.text(market, "Market").toLowerCase(Locale.ROOT);
    }
}

