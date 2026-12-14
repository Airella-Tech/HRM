package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.Service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientResponseException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Small helpers shared by the Employee Assistant tools: calling the Employee Service
 * (with useful logging), reading JSON safely, and validating arguments from the AI.
 */
final class EmployeeToolSupport {

    private static final Logger log = LoggerFactory.getLogger(EmployeeToolSupport.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern TIME = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");

    private EmployeeToolSupport() {
    }

    // ------------------------------------------------------------------ API calls

    /** GET on the Employee Service. A failing call is logged with its status and body, then rethrown. */
    static JsonNode get(HrmApiClient api, String path, UserContext user) {
        try {
            return api.get(Service.EMPLOYEE, path, user);
        } catch (RestClientResponseException ex) {
            logFailure("GET", path, ex);
            throw ex;
        }
    }

    /** POST on the Employee Service. A failing call is logged with its status and body, then rethrown. */
    static JsonNode post(HrmApiClient api, String path, Object body, UserContext user) {
        try {
            return api.post(Service.EMPLOYEE, path, body, user);
        } catch (RestClientResponseException ex) {
            logFailure("POST", path, ex);
            throw ex;
        }
    }

    private static void logFailure(String method, String path, RestClientResponseException ex) {
        log.warn("Employee Service {} {} -> HTTP {} body={}", method, path,
                ex.getStatusCode().value(), abbreviate(ex.getResponseBodyAsString(), 500));
    }

    /**
     * The message the Employee Service gave for a rejected request (HTTP 4xx), so the bot can
     * explain e.g. "leave dates overlap". Returns null for 5xx / unreadable bodies.
     */
    static String clientErrorMessage(RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        if (status < 400 || status >= 500) {
            return null;
        }
        try {
            JsonNode body = MAPPER.readTree(ex.getResponseBodyAsString());
            for (String field : new String[]{"message", "error", "detail"}) {
                String value = body.path(field).asText("");
                if (!value.isBlank()) {
                    return abbreviate(value.trim(), 300);
                }
            }
        } catch (Exception ignored) {
            // body is not JSON
        }
        return null;
    }

    // ------------------------------------------------------------------ reading JSON

    /** The "data" field of the usual {success, message, data} wrapper (or the node itself if there is none). */
    static JsonNode data(JsonNode response) {
        if (response == null || response.isNull() || response.isMissingNode()) {
            return null;
        }
        return response.has("data") ? response.get("data") : response;
    }

    static boolean isEmpty(JsonNode node) {
        return node == null || node.isNull() || node.isMissingNode()
                || ((node.isArray() || node.isObject()) && node.isEmpty());
    }

    /** First non-blank value among the given field names, or "-". Several names = tolerate naming differences. */
    static String text(JsonNode node, String... fields) {
        if (node != null) {
            for (String field : fields) {
                JsonNode value = node.path(field);
                if (!value.isMissingNode() && !value.isNull() && !value.asText().isBlank()) {
                    return value.asText();
                }
            }
        }
        return "-";
    }

    /** "2026-12-09T09:02:11" or "09:02:11" -> "09:02". Anything else is returned unchanged. */
    static String shortTime(String value) {
        if (value == null || value.equals("-")) {
            return "-";
        }
        String time = value.contains("T") ? value.substring(value.indexOf('T') + 1) : value;
        return time.length() >= 5 && time.charAt(2) == ':' ? time.substring(0, 5) : value;
    }

    // ------------------------------------------------------------------ validating AI arguments

    static LocalDate date(Map<String, Object> args, String key, String label) {
        Object raw = args == null ? null : args.get(key);
        if (raw == null || String.valueOf(raw).isBlank()) {
            throw new IllegalArgumentException("The " + label + " is required.");
        }
        try {
            return LocalDate.parse(String.valueOf(raw).trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("The " + label + " must be a real date in YYYY-MM-DD format.");
        }
    }

    /** Free text from the AI, cleaned of unusual characters and limited in length. */
    static String requiredText(Map<String, Object> args, String key, String label, int max) {
        Object raw = args == null ? null : args.get(key);
        String clean = raw == null ? "" : String.valueOf(raw)
                .replaceAll("[^\\p{L}\\p{N} .,'()\\-:;!?/]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("The " + label + " is required. Ask the user for it.");
        }
        if (clean.length() > max) {
            throw new IllegalArgumentException("The " + label + " is too long (maximum " + max + " characters).");
        }
        return clean;
    }

    /**
     * Text that is safe to place in a URL query string without encoding: letters, digits, space and . , - ( ) only.
     * Used for the attendance adjustment reason, which the Employee Service takes as a query parameter.
     */
    static String queryText(String value, int max) {
        String clean = value == null ? "" : value.replaceAll("[^\\p{L}\\p{N} .,()\\-]", " ").replaceAll("\\s+", " ").trim();
        return clean.length() > max ? clean.substring(0, max).trim() : clean;
    }

    /** Optional HH:mm (24h) time, or null when not given. */
    static String optionalTime(Map<String, Object> args, String key, String label) {
        Object raw = args == null ? null : args.get(key);
        if (raw == null || String.valueOf(raw).isBlank()) {
            return null;
        }
        String value = String.valueOf(raw).trim();
        if (!TIME.matcher(value).matches()) {
            throw new IllegalArgumentException("The " + label + " must be a time in HH:mm (24-hour) format.");
        }
        return value;
    }

    /** Monday-Friday days from..to inclusive (an estimate: public holidays are not known here). */
    static long weekdays(LocalDate from, LocalDate to) {
        long count = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            DayOfWeek day = d.getDayOfWeek();
            if (day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY) {
                count++;
            }
        }
        return count;
    }

    static String abbreviate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max - 3) + "...";
    }
}
