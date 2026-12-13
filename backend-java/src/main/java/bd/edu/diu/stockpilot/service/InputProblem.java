package bd.edu.diu.stockpilot.service;

import java.util.Map;

/** Stable form feedback shared by the web and offline adapters. */
public final class InputProblem extends IllegalArgumentException {
    private final String code;
    private final Map<String, String> fields;

    public InputProblem(String code, Map<String, String> fields) {
        super(code);
        this.code = code;
        this.fields = Map.copyOf(fields);
    }

    public String code() { return code; }
    public Map<String, String> fields() { return fields; }

    public static String legacyCode(String message, String fallback) {
        if (message == null) return fallback;
        return switch (message) {
            case "Some stock is committed to a pending warehouse transfer",
                 "Requested transfer exceeds available personal stock",
                 "Transfer exceeds available personal stock" -> "STOCK_COMMITTED";
            case "Storage capacity exceeded", "Storage unit capacity exceeded",
                 "Personal storage unavailable or capacity exceeded",
                 "Storage unit no longer has enough compatible space" -> "INSUFFICIENT_CAPACITY";
            case "Product is incompatible with configured storage conditions",
                 "Configured storage is incompatible with this product",
                 "No compatible storage unit has enough available space",
                 "Choose the agreed storage type" -> "INCOMPATIBLE_STORAGE";
            case "Quantity must be positive" -> "INVALID_QUANTITY";
            case "Choose an arrival date within the next two years" -> "INVALID_BOOKING_DATE";
            case "Storage duration must be 1 to 3650 days",
                 "Extension must be 1 to 3650 days",
                 "Enter a whole number of additional days" -> "INVALID_DURATION";
            case "Action is unavailable in the current booking stage",
                 "Record product arrival before physical inspection",
                 "Choose a storage unit before receiving", "Confirm physical receiving first" -> "WORKFLOW_STATE";
            case "Mutation key was already used with different input",
                 "Idempotency key conflicts with previous input",
                 "Idempotency key was used for different input" -> "DUPLICATE_REQUEST";
            case "Only issued invoices accept payment","Payment exceeds invoice balance","Payment exceeds outstanding amount" -> "BILLING_RESTRICTION";
            case "No personal Gemini key configured. Local business operations remain available." -> "AI_CONFIGURATION_REQUIRED";
            case "A positive price is required","Unsupported price type","Price must be positive" -> "INVALID_MARKET_PRICE";
            case "Withdrawal quantity exceeds remaining stock", "Insufficient available stock",
                 "Sale quantity exceeds remaining stock" -> "INSUFFICIENT_STOCK";
            default -> fallback;
        };
    }
}

