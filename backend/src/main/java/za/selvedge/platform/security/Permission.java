package za.selvedge.platform.security;

/** Fine-grained actions. Code checks permissions, never role names. */
public enum Permission {
    CLIENT_READ,
    CLIENT_WRITE,
    /** Mark a client file restricted and choose who may open it. */
    CLIENT_RESTRICT,
    /** Open any restricted client file in the firm, for supervision. */
    CLIENT_READ_ALL_RESTRICTED,
    HOUSEHOLD_WRITE,
    AUDIT_READ,
    USER_MANAGE
}
