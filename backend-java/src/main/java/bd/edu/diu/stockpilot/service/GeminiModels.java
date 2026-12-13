package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;

/** Shared credential and model policy. Transports supply pages without exposing the key to the UI. */
public final class GeminiModels {
    private static final String GENERATE = "generateContent";
    private final Map<String, Cached> cache = new HashMap<>();
    private final Map<String, Instant> refreshes = new HashMap<>();

    private record Cached(byte[] fingerprint, Instant until, List<Map<String,Object>> models) { }

    public static String credential(String input) {
        String key = input == null ? "" : input.strip();
        if (key.isEmpty()) throw new ProviderFailure("AI_KEY_REQUIRED");
        // Visible ASCII is safe in an HTTP header. The entire opaque credential is otherwise preserved.
        if (key.length() > 8192 || key.chars().anyMatch(c -> c < 33 || c > 126))
            throw new ProviderFailure("AI_KEY_MALFORMED");
        return key;
    }

    public static String modelId(String input) {
        String value = input == null ? "" : input.strip();
        if (value.startsWith("models/")) value = value.substring(7);
        if (!value.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}"))
            throw new ProviderFailure("AI_MODEL_INVALID");
        return value;
    }

    public static String generationPath(String model) {
        return "/v1beta/models/" + modelId(model) + ":generateContent";
    }

    public static String listingPath(String token) {
        return "/v1beta/models?pageSize=40" + (token.isEmpty() ? "" :
            "&pageToken=" + java.net.URLEncoder.encode(token, StandardCharsets.UTF_8));
    }

    public List<Map<String,Object>> discover(String owner, String key, boolean refresh,
        Function<String,Map<String,Object>> fetchPage) {
        byte[] fingerprint = fingerprint(key);
        Instant now = Instant.now();
        synchronized (this) {
            Cached saved = cache.get(owner);
            if (!refresh && saved != null && now.isBefore(saved.until()) &&
                MessageDigest.isEqual(saved.fingerprint(), fingerprint)) return saved.models();
            refreshes.entrySet().removeIf(entry -> entry.getValue().isBefore(now.minusSeconds(10)));
            cache.entrySet().removeIf(entry -> entry.getValue().until().isBefore(now));
            if (refreshes.containsKey(owner) || refreshes.size() >= 512)
                throw new ProviderFailure("AI_DISCOVERY_LIMITED");
            refreshes.put(owner, now);
        }

        var models = new LinkedHashMap<String,Map<String,Object>>();
        var tokens = new HashSet<String>();
        String token = "";
        do {
            if (token.length() > 4096 || !tokens.add(token) || tokens.size() > 20)
                throw new ProviderFailure("INVALID_RESPONSE");
            Map<String,Object> page = fetchPage.apply(token);
            Object entries = page.get("models");
            if (entries != null && !(entries instanceof List<?>))
                throw new ProviderFailure("INVALID_RESPONSE");
            if (entries instanceof List<?> rows) for (Object row : rows) {
                if (!(row instanceof Map<?,?> candidate)) continue;
                var model = eligible(candidate);
                if (!model.isEmpty()) models.putIfAbsent((String) model.get("id"), model);
            }
            Object next = page.get("nextPageToken");
            if (next != null && !(next instanceof String)) throw new ProviderFailure("INVALID_RESPONSE");
            token = Objects.toString(next, "");
        } while (!token.isEmpty());

        List<Map<String,Object>> result = List.copyOf(models.values());
        synchronized (this) {
            if (cache.size() < 512 || cache.containsKey(owner))
                cache.put(owner, new Cached(fingerprint, Instant.now().plusSeconds(600), result));
        }
        return result;
    }

    private static Map<String,Object> eligible(Map<?,?> model) {
        String name = Objects.toString(model.get("name"), "");
        if (!name.startsWith("models/") || !(model.get("supportedGenerationMethods") instanceof List<?> methods)
            || !methods.contains(GENERATE)) return Map.of();
        String id;
        try { id = modelId(name); }
        catch (ProviderFailure invalid) { return Map.of(); }
        String identifier = id.toLowerCase(Locale.ROOT);
        // Some specialized models list generateContent even though they produce media or require tools.
        if (!identifier.startsWith("gemini-") || identifier.matches(".*(?:image|vision|tts|audio|live|embedding|robotics|computer-use|agent|research|aqa).*"))
            return Map.of();
        String display = Objects.toString(model.get("displayName"), id);
        if (display.isBlank() || display.length() > 160 || display.chars().anyMatch(Character::isISOControl)) display = id;
        return Map.of("id", id, "displayName", display, "capabilities", List.of(GENERATE),
            "efficient", efficiency(id) < 2, "candidateStatus", "DISCOVERED");
    }

    private static int efficiency(String id) {
        String value = id.toLowerCase(Locale.ROOT);
        if (!value.contains("-flash") || value.matches(".*(?:preview|experimental|latest|-exp).*")) return 2;
        return value.contains("-flash-lite") ? 0 : 1;
    }

    public synchronized List<Map<String,Object>> cached(String owner, String key) {
        Cached saved = cache.get(owner);
        if (saved == null || Instant.now().isAfter(saved.until()) ||
            !MessageDigest.isEqual(saved.fingerprint(), fingerprint(key))) return List.of();
        return saved.models();
    }

    public static String selection(String mode, String input, List<Map<String,Object>> models, String previous) {
        if ("AUTOMATIC".equals(mode)) return models.isEmpty() ? previous : automatic(models, previous);
        if (!"MANUAL".equals(mode)) throw new ProviderFailure("AI_SELECTION_INVALID");
        String id = modelId(input);
        if ((!models.isEmpty() || !id.equals(previous)) && models.stream().noneMatch(model -> id.equals(model.get("id"))))
            throw new ProviderFailure("AI_MODEL_UNAVAILABLE");
        return id;
    }

    public static String automatic(List<Map<String,Object>> models, String previous) {
        if (models.stream().anyMatch(model -> previous.equals(model.get("id")) && Boolean.TRUE.equals(model.get("efficient"))))
            return previous;
        return models.stream().map(model -> (String)model.get("id")).filter(id -> efficiency(id) < 2)
            .min(Comparator.comparingInt(GeminiModels::efficiency).thenComparing(Comparator.reverseOrder())).orElse("");
    }

    public static String failure(int http, Map<String,Object> body) {
        Map<String,Object> error = ProductConversation.map(body.get("error"));
        String status = Objects.toString(error.get("status"), "");
        String message = Objects.toString(error.get("message"), "").toLowerCase(Locale.ROOT);
        Set<String> reasons = new HashSet<>();
        if (error.get("details") instanceof List<?> details)
            for (Object detail : details) reasons.add(Objects.toString(ProductConversation.map(detail).get("reason"), ""));
        if (reasons.contains("API_KEY_INVALID") || reasons.contains("API_KEY_EXPIRED") || http == 401 || status.equals("UNAUTHENTICATED"))
            return "PROVIDER_AUTHENTICATION_FAILED";
        if (reasons.contains("API_KEY_SERVICE_BLOCKED") || reasons.contains("API_KEY_HTTP_REFERRER_BLOCKED") ||
            reasons.contains("API_KEY_IP_ADDRESS_BLOCKED") || reasons.contains("SERVICE_DISABLED"))
            return "AI_PROJECT_RESTRICTED";
        if (http == 429 || status.equals("RESOURCE_EXHAUSTED")) return "PROVIDER_RATE_LIMITED";
        if (http >= 500) return "PROVIDER_UNAVAILABLE";
        if (message.contains("not supported for generatecontent") || message.contains("does not support generatecontent"))
            return "AI_GENERATION_UNSUPPORTED";
        if (http == 403 || status.equals("PERMISSION_DENIED")) return "AI_PROJECT_RESTRICTED";
        if (http == 404 || status.equals("NOT_FOUND")) return "AI_MODEL_UNAVAILABLE";
        if (http == 400 && (message.contains("api key") || message.contains("api_key")))
            return "AI_CREDENTIAL_CONFIGURATION";
        return "PROVIDER_REQUEST_REJECTED";
    }

    private static byte[] fingerprint(String key) {
        try { return MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
