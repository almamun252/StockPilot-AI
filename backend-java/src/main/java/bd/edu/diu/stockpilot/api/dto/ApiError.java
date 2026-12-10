package bd.edu.diu.stockpilot.api.dto;

import java.util.Map;

public final class ApiError {
    private final String code;
    private final String message;
    private final Map<String,String> fieldErrors;
    private final String correlationId;
    public ApiError(String code,String message,Map<String,String> fieldErrors,String correlationId) {
        this.code=code; this.message=message; this.fieldErrors=Map.copyOf(fieldErrors); this.correlationId=correlationId;
    }
    public String getCode() { return code; }
    public String getMessage() { return message; }
    public Map<String,String> getFieldErrors() { return fieldErrors; }
    public String getCorrelationId() { return correlationId; }
}

