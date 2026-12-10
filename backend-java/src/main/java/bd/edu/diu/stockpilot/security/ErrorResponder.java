package bd.edu.diu.stockpilot.security;

import bd.edu.diu.stockpilot.api.dto.ApiError;
import jakarta.servlet.http.*;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.Map;

public final class ErrorResponder {
    private final JsonMapper json;
    public ErrorResponder(JsonMapper json) { this.json=json; }
    public void write(HttpServletRequest request,HttpServletResponse response,int status,String code,String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control","no-store");
        json.writeValue(response.getWriter(),new ApiError(code,message,Map.of(),correlation(request)));
    }
    public static String correlation(HttpServletRequest request) {
        Object id=request.getAttribute("stockpilot.correlationId");
        return id==null ? "unavailable" : id.toString();
    }
}

