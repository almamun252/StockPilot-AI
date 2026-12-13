package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.api.dto.ApiError;
import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.security.ErrorResponder;
import bd.edu.diu.stockpilot.service.InputProblem;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.*;
import org.springframework.web.bind.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import java.util.*;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger LOG=LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(bd.edu.diu.stockpilot.application.operations.StaleBatchException.class)
    public ResponseEntity<ApiError> stale(HttpServletRequest request) { return result(412,"STALE_BATCH","Batch version has changed",Map.of(),request); }
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> uploadSize(HttpServletRequest request) { return result(413,"UPLOAD_TOO_LARGE","CSV upload exceeds1MiB",Map.of(),request); }
    @ExceptionHandler({org.springframework.web.multipart.MultipartException.class,org.springframework.web.multipart.support.MissingServletRequestPartException.class,java.time.DateTimeException.class})
    public ResponseEntity<ApiError> malformedUpload(HttpServletRequest request) { return result(400,"INVALID_REQUEST","Invalid multipart file or date",Map.of(),request); }
    @ExceptionHandler(bd.edu.diu.stockpilot.infrastructure.ai.CredentialStorageException.class)
    public ResponseEntity<ApiError> credentialStorage(HttpServletRequest request) { return result(503,"CREDENTIAL_STORAGE_UNAVAILABLE","Restore the original master key or contact the administrator",Map.of(),request); }
    @ExceptionHandler(AccountException.class)
    public ResponseEntity<ApiError> account(AccountException error,HttpServletRequest request) {
        int status=switch(error.getKind()) {
            case INVALID -> 400; case UNAUTHENTICATED -> 401; case FORBIDDEN -> 403;
            case NOT_FOUND -> 404; case CONFLICT -> 409; case PRECONDITION -> 428; case RATE_LIMITED -> 429;
        };
        String code=error.getKind()==AccountException.Kind.UNAUTHENTICATED ? "AUTHENTICATION_FAILED" : error.getKind().name();
        String classified=InputProblem.legacyCode(error.getMessage(),code);
        return result(status,classified,classified.equals(code)?error.getMessage():"Review the operation details",Map.of(),request);
    }
    @ExceptionHandler(InputProblem.class)
    public ResponseEntity<ApiError> inputProblem(InputProblem error,HttpServletRequest request) {
        int status=switch(error.code()) {
            case "CHAT_NOT_FOUND" -> 404;
            case "CHAT_CONTEXT_FAILED" -> 503;
            case "CHAT_CHANGED","CHAT_FULL" -> 409;
            default -> 400;
        };
        return result(status,error.code(),"Review the conversation or form details",error.fields(),request);
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> validation(MethodArgumentNotValidException error,HttpServletRequest request) {
        Map<String,String> fields=new LinkedHashMap<>();
        error.getBindingResult().getFieldErrors().forEach(field -> fields.putIfAbsent(field.getField(),switch(Objects.toString(field.getCode(),"")) {
            case "NotNull","NotBlank","NotEmpty" -> "FIELD_REQUIRED";
            case "Positive" -> "POSITIVE_VALUE_REQUIRED";
            case "PositiveOrZero","DecimalMin","Min" -> "CHECK_MINIMUM";
            case "Max","DecimalMax" -> "CHECK_MAXIMUM";
            case "Email" -> "EMAIL_REQUIRED";
            case "Size","Length" -> "CHECK_LENGTH";
            default -> "CHECK_VALUE";
        }));
        return result(400,"VALIDATION_FAILED","Request validation failed",fields,request);
    }
    @ExceptionHandler({HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class,
                       MissingRequestHeaderException.class,IllegalArgumentException.class,ArithmeticException.class,ConstraintViolationException.class})
    public ResponseEntity<ApiError> invalid(Exception error,HttpServletRequest request) {
        return result(400,InputProblem.legacyCode(error.getMessage(),"INVALID_REQUEST"),"Check the supplied information",Map.of(),request);
    }
    @ExceptionHandler(bd.edu.diu.stockpilot.domain.exception.StockPilotException.class)
    public ResponseEntity<ApiError> domain(bd.edu.diu.stockpilot.domain.exception.StockPilotException error,HttpServletRequest request) {
        return result(409,InputProblem.legacyCode(error.getMessage(),"DOMAIN_CONFLICT"),"Operation conflicts with the current business state",Map.of(),request);
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> conflict(DataIntegrityViolationException error,HttpServletRequest request) {
        return result(409,"CONFLICT","Resource data conflicts with a database constraint",Map.of(),request);
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiError> unavailable(DataAccessException error,HttpServletRequest request) {
        return result(503,"DATABASE_UNAVAILABLE","Account service temporarily unavailable",Map.of(),request);
    }
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> method(HttpRequestMethodNotSupportedException error,HttpServletRequest request) {
        return result(405,"METHOD_NOT_ALLOWED","Method not allowed",Map.of(),request);
    }
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> media(HttpMediaTypeNotSupportedException error,HttpServletRequest request) {
        return result(415,"UNSUPPORTED_MEDIA_TYPE","Use application/json",Map.of(),request);
    }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception error,HttpServletRequest request) {
        // Log a safe type/correlation, never the DTO, password, SQL parameters or internal exception message.
        LOG.error("Request failed type={} correlationId={}",error.getClass().getSimpleName(),ErrorResponder.correlation(request));
        return result(500,"INTERNAL_ERROR","Request could not be completed",Map.of(),request);
    }
    private ResponseEntity<ApiError> result(int status,String code,String message,Map<String,String> fields,HttpServletRequest request) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(new ApiError(code,message,fields,ErrorResponder.correlation(request)));
    }
}
