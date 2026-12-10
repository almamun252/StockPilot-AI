package bd.edu.diu.stockpilot.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class RequestBoundaryFilter extends OncePerRequestFilter {
    private static final int MAX_JSON_BYTES=16384;
    private final Set<String> origins;
    private final ErrorResponder errors;
    private final boolean requireSecureTransport;
    public RequestBoundaryFilter(Set<String> origins,ErrorResponder errors,boolean requireSecureTransport) {
        this.origins=Set.copyOf(origins); this.errors=errors; this.requireSecureTransport=requireSecureTransport;
    }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        String correlation=UUID.randomUUID().toString();
        request.setAttribute("stockpilot.correlationId",correlation);
        response.setHeader("X-Correlation-ID",correlation);
        response.setHeader("Cache-Control","no-store");
        response.setHeader("X-Content-Type-Options","nosniff");
        if (requireSecureTransport && !request.isSecure() && !"/api/v1/health".equals(request.getRequestURI())) {
            errors.write(request,response,400,"HTTPS_REQUIRED","HTTPS is required");
            return;
        }
        if (CorsUtils.isCorsRequest(request) && !origins.contains(request.getHeader("Origin"))) {
            errors.write(request,response,403,"CORS_REJECTED","Origin is not permitted");
            return;
        }
        String method=request.getMethod();
        String type=request.getContentType();
        if (("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method)) && type!=null && type.toLowerCase(Locale.ROOT).startsWith("application/json")) {
            if (request.getContentLengthLong()>MAX_JSON_BYTES) {
                errors.write(request,response,413,"REQUEST_TOO_LARGE","Request body is too large"); return;
            }
            byte[] body=request.getInputStream().readNBytes(MAX_JSON_BYTES+1);
            if (body.length>MAX_JSON_BYTES) { errors.write(request,response,413,"REQUEST_TOO_LARGE","Request body is too large"); return; }
            chain.doFilter(new BufferedRequest(request,body),response);
        } else { chain.doFilter(request,response); }
    }
    private static final class BufferedRequest extends HttpServletRequestWrapper {
        private final byte[] body;
        private BufferedRequest(HttpServletRequest request,byte[] body) { super(request); this.body=body; }
        @Override public ServletInputStream getInputStream() {
            ByteArrayInputStream input=new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public int read() { return input.read(); }
                @Override public boolean isFinished() { return input.available()==0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { throw new IllegalStateException("Synchronous JSON requests only"); }
            };
        }
        @Override public BufferedReader getReader() { return new BufferedReader(new InputStreamReader(getInputStream(),StandardCharsets.UTF_8)); }
        @Override public int getContentLength() { return body.length; }
        @Override public long getContentLengthLong() { return body.length; }
    }
}

