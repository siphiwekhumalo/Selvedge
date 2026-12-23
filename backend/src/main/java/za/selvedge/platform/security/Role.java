package za.selvedge.platform.security;

import static za.selvedge.platform.security.Permission.AUDIT_READ;
import static za.selvedge.platform.security.Permission.CLIENT_ERASE;
import static za.selvedge.platform.security.Permission.CLIENT_READ;
import static za.selvedge.platform.security.Permission.CLIENT_READ_ALL_RESTRICTED;
import static za.selvedge.platform.security.Permission.CLIENT_RESTRICT;
import static za.selvedge.platform.security.Permission.CLIENT_WRITE;
import static za.selvedge.platform.security.Permission.FACT_FIND_COMPLETE;
import static za.selvedge.platform.security.Permission.HOUSEHOLD_WRITE;
import static za.selvedge.platform.security.Permission.RETENTION_MANAGE;
import static za.selvedge.platform.security.Permission.USER_MANAGE;

import java.util.EnumSet;
import java.util.Set;

/** The four roles a South African advice practice works with, and what each may do. */
public enum Role {
    PRACTICE_MANAGER("Practice manager",
            EnumSet.of(CLIENT_READ, CLIENT_WRITE, CLIENT_RESTRICT, HOUSEHOLD_WRITE, FACT_FIND_COMPLETE, AUDIT_READ,
                    USER_MANAGE, RETENTION_MANAGE, CLIENT_ERASE)),
    ADVISER("Adviser",
            EnumSet.of(CLIENT_READ, CLIENT_WRITE, CLIENT_RESTRICT, HOUSEHOLD_WRITE, FACT_FIND_COMPLETE)),
    PARAPLANNER("Paraplanner",
            EnumSet.of(CLIENT_READ, CLIENT_WRITE, HOUSEHOLD_WRITE)),
    COMPLIANCE("Compliance officer",
            EnumSet.of(CLIENT_READ, CLIENT_READ_ALL_RESTRICTED, AUDIT_READ, RETENTION_MANAGE));

    private final String label;
    private final Set<Permission> permissions;

    Role(String label, Set<Permission> permissions) {
        this.label = label;
        this.permissions = permissions;
    }

    public String label() {
        return label;
    }

    public Set<Permission> permissions() {
        return permissions;
    }

    public boolean can(Permission permission) {
        return permissions.contains(permission);
    }
}
