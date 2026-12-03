package org.acme.employeescheduling.config;

/**
 * Every user works with their own schedule version, identified by the X-Session-Id header
 * (same as food-packaging-quarkus). Requests without it use the default version.
 */
public final class SessionHeader {

    public static final String HEADER = "X-Session-Id";
    public static final String DEFAULT_SESSION_ID = "default_session_id";

    /** Longest session id written to the log. */
    static final int MAX_LOG_LENGTH = 64;

    private SessionHeader() {
    }

    /**
     * The session id as it may be written to the log. It comes from a request header, so a client could put line
     * breaks into it and forge log lines: every character except letters, digits, '-', '_' and '.' becomes '_', and
     * the id is cut to {@value #MAX_LOG_LENGTH} characters.
     */
    public static String forLog(String sessionId) {
        if (sessionId == null) {
            return "null";
        }
        String id = sessionId.length() > MAX_LOG_LENGTH ? sessionId.substring(0, MAX_LOG_LENGTH) + "…" : sessionId;
        return id.replaceAll("[^A-Za-z0-9._\\-…]", "_");
    }
}
