package za.selvedge.platform.web;

/** Exceptions that map directly to HTTP problem responses. */
public final class ApiExceptions {

    private ApiExceptions() {
    }

    /** Also used when a record exists but the user may not see it, so existence is not revealed. */
    public static class NotFound extends RuntimeException {
        public NotFound(String message) {
            super(message);
        }
    }

    public static class Conflict extends RuntimeException {
        public Conflict(String message) {
            super(message);
        }
    }

    public static class BadRequest extends RuntimeException {
        public BadRequest(String message) {
            super(message);
        }
    }

    public static class Forbidden extends RuntimeException {
        public Forbidden(String message) {
            super(message);
        }
    }
}
