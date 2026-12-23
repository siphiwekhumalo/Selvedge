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
    /** Freeze a fact find draft as a numbered version. Paraplanners prepare; advisers complete. */
    FACT_FIND_COMPLETE,
    /** Place or release a legal hold, and review clients due for erasure. */
    RETENTION_MANAGE,
    /** Erase a former client's personal information once retention has ended. */
    CLIENT_ERASE,
    AUDIT_READ,
    USER_MANAGE
}
