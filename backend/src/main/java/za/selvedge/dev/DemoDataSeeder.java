package za.selvedge.dev;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import za.selvedge.clients.Client;
import za.selvedge.clients.ClientAccessGrant;
import za.selvedge.clients.ClientAccessGrantRepository;
import za.selvedge.clients.ClientRelationship;
import za.selvedge.clients.ClientRelationshipRepository;
import za.selvedge.clients.ClientRepository;
import za.selvedge.households.Household;
import za.selvedge.households.HouseholdMember;
import za.selvedge.households.HouseholdMemberRepository;
import za.selvedge.households.HouseholdRepository;
import za.selvedge.identity.AppUser;
import za.selvedge.identity.AppUserRepository;
import za.selvedge.identity.Firm;
import za.selvedge.identity.FirmRepository;
import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.Role;
import za.selvedge.platform.tenancy.TenantContext;

/**
 * Creates a fictional practice for local development and demos. Runs only when
 * selvedge.seed-demo-data=true and the database has no firms. Every person here is invented.
 */
@Component
@ConditionalOnProperty(name = "selvedge.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "selvedge-demo-2027";

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final FirmRepository firms;
    private final AppUserRepository users;
    private final ClientRepository clients;
    private final ClientAccessGrantRepository grants;
    private final ClientRelationshipRepository relationships;
    private final HouseholdRepository households;
    private final HouseholdMemberRepository members;
    private final AuditService audit;
    private final PasswordEncoder passwords;
    private final TransactionTemplate tx;

    public DemoDataSeeder(FirmRepository firms, AppUserRepository users, ClientRepository clients,
                          ClientAccessGrantRepository grants, ClientRelationshipRepository relationships,
                          HouseholdRepository households,
                          HouseholdMemberRepository members, AuditService audit, PasswordEncoder passwords,
                          TransactionTemplate tx) {
        this.firms = firms;
        this.users = users;
        this.clients = clients;
        this.grants = grants;
        this.relationships = relationships;
        this.households = households;
        this.members = members;
        this.audit = audit;
        this.passwords = passwords;
        this.tx = tx;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (firms.anyFirmExists()) {
            return;
        }
        Firm firm = new Firm("Kloof Street Advisory", "FSP 99001");
        TenantContext.runAs(firm.getId(), () -> tx.executeWithoutResult(s -> {
            firms.save(firm);
            seed(firm);
        }));
        log.info("Seeded demo firm '{}'. Sign in as thandi@kloofstreet.example with password {}",
                firm.getName(), DEMO_PASSWORD);
    }

    private void seed(Firm firm) {
        String hash = passwords.encode(DEMO_PASSWORD);
        UUID f = firm.getId();
        AppUser thandi = users.save(new AppUser(f, "thandi@kloofstreet.example", "Thandi Mokoena", Role.PRACTICE_MANAGER, hash));
        AppUser pieter = users.save(new AppUser(f, "pieter@kloofstreet.example", "Pieter van Wyk", Role.ADVISER, hash));
        AppUser ayesha = users.save(new AppUser(f, "ayesha@kloofstreet.example", "Ayesha Patel", Role.ADVISER, hash));
        users.save(new AppUser(f, "sipho@kloofstreet.example", "Sipho Ndlovu", Role.PARAPLANNER, hash));
        users.save(new AppUser(f, "lerato@kloofstreet.example", "Lerato Dube", Role.COMPLIANCE, hash));

        Client nomsa = client(f, "Nomsa", "Khumalo", null, LocalDate.of(1979, 4, 12), Client.MaritalStatus.MARRIED_ANC_ACCRUAL, pieter, Client.Status.ACTIVE);
        Client bongani = client(f, "Bongani", "Khumalo", null, LocalDate.of(1977, 9, 3), Client.MaritalStatus.MARRIED_ANC_ACCRUAL, pieter, Client.Status.ACTIVE);
        Client lwazi = client(f, "Lwazi", "Khumalo", null, LocalDate.of(2008, 1, 22), Client.MaritalStatus.SINGLE, pieter, Client.Status.ACTIVE);
        Client johan = client(f, "Johannes", "Botha", "Johan", LocalDate.of(1958, 11, 30), Client.MaritalStatus.WIDOWED, pieter, Client.Status.ACTIVE);
        Client fatima = client(f, "Fatima", "Davids", null, LocalDate.of(1990, 6, 15), Client.MaritalStatus.SINGLE, ayesha, Client.Status.ACTIVE);
        Client rajesh = client(f, "Rajesh", "Naidoo", "Raj", LocalDate.of(1984, 2, 7), Client.MaritalStatus.MARRIED_COP, ayesha, Client.Status.ACTIVE);
        Client priya = client(f, "Priya", "Naidoo", null, LocalDate.of(1986, 8, 19), Client.MaritalStatus.MARRIED_COP, ayesha, Client.Status.ACTIVE);
        client(f, "Anele", "Mthembu", null, LocalDate.of(1995, 12, 1), Client.MaritalStatus.SINGLE, ayesha, Client.Status.PROSPECT);
        client(f, "Charlotte", "Fourie", "Lottie", LocalDate.of(1969, 3, 25), Client.MaritalStatus.DIVORCED, pieter, Client.Status.PROSPECT);
        Client gerrit = client(f, "Gerrit", "Steyn", null, LocalDate.of(1962, 7, 9), Client.MaritalStatus.MARRIED_ANC, pieter, Client.Status.INACTIVE);

        // A staff member's own file: restricted to their adviser and the practice manager.
        gerrit.setRestricted(true);
        clients.save(gerrit);
        grants.save(new ClientAccessGrant(gerrit.getId(), thandi.getId(), f, thandi.getId()));

        household(f, "Khumalo family", Map.of(
                nomsa, HouseholdMember.Relationship.PRIMARY,
                bongani, HouseholdMember.Relationship.SPOUSE,
                lwazi, HouseholdMember.Relationship.DEPENDANT));
        household(f, "Naidoo household", Map.of(
                rajesh, HouseholdMember.Relationship.PRIMARY,
                priya, HouseholdMember.Relationship.SPOUSE));
        household(f, "Botha", Map.of(johan, HouseholdMember.Relationship.PRIMARY));
        household(f, "Davids", Map.of(fatima, HouseholdMember.Relationship.PRIMARY));

        // A foreign national, recorded by passport.
        Client amelia = client(f, "Amelia", "Hart", null, LocalDate.of(1988, 10, 4), Client.MaritalStatus.SINGLE, ayesha, Client.Status.ACTIVE);
        amelia.setIdType(Client.IdType.PASSPORT);
        amelia.setIdNumber("C4X7K2M9");
        amelia.setPassportCountry("GB");
        amelia.setNationality("GB");
        clients.save(amelia);

        // Entities, linked to the people who control and benefit from them.
        Client trust = entity(f, Client.Kind.TRUST, "Khumalo Family Trust", "IT 2317/2014", pieter);
        trust.setTrustType(Client.TrustType.INTER_VIVOS);
        clients.save(trust);
        link(f, trust, nomsa, ClientRelationship.Role.FOUNDER, null);
        link(f, trust, nomsa, ClientRelationship.Role.TRUSTEE, null);
        link(f, trust, bongani, ClientRelationship.Role.TRUSTEE, null);
        link(f, trust, lwazi, ClientRelationship.Role.BENEFICIARY, null);
        Client company = entity(f, Client.Kind.COMPANY, "Naidoo Consulting Engineers (Pty) Ltd", "2011/004512/07", ayesha);
        company.setTradingName("NCE");
        clients.save(company);
        link(f, company, rajesh, ClientRelationship.Role.DIRECTOR, null);
        link(f, company, rajesh, ClientRelationship.Role.SHAREHOLDER, new BigDecimal("60"));
        link(f, company, priya, ClientRelationship.Role.SHAREHOLDER, new BigDecimal("40"));

        // A former client whose retention period has ended, to show erasure.
        Client marius = client(f, "Marius", "Venter", null, LocalDate.of(1949, 5, 17), Client.MaritalStatus.WIDOWED, pieter, Client.Status.ACTIVE);
        marius.setStatus(Client.Status.INACTIVE, LocalDate.now().minusYears(7));
        clients.save(marius);

        audit.writeAs(null, "DEMO_DATA_SEEDED", "FIRM", f, "Demo practice created", null);
    }

    private Client client(UUID firmId, String first, String last, String preferred, LocalDate dob,
                          Client.MaritalStatus marital, AppUser adviser, Client.Status status) {
        Client c = new Client(firmId, Client.Kind.INDIVIDUAL);
        c.setFirstName(first);
        c.setLastName(last);
        c.setPreferredName(preferred);
        c.setIdType(Client.IdType.SA_ID);
        c.setIdNumber(fakeSaId(dob, first.hashCode()));
        c.setDateOfBirth(dob);
        c.setMaritalStatus(marital);
        c.setEmail((preferred == null ? first : preferred).toLowerCase() + "." + last.toLowerCase() + "@example.com");
        c.setMobile("+2782555" + String.format("%04d", Math.floorMod(first.hashCode(), 10000)));
        c.setAdviserId(adviser.getId());
        c.setStatus(status, LocalDate.now());
        return clients.save(c);
    }

    private Client entity(UUID firmId, Client.Kind kind, String name, String registration, AppUser adviser) {
        Client c = new Client(firmId, kind);
        c.setLegalName(name);
        c.setRegistrationNumber(registration);
        c.setRegistrationCountry("ZA");
        c.setAdviserId(adviser.getId());
        c.setStatus(Client.Status.ACTIVE, LocalDate.now());
        return clients.save(c);
    }

    private void link(UUID firmId, Client entity, Client party, ClientRelationship.Role role, BigDecimal share) {
        relationships.save(new ClientRelationship(firmId, entity.getId(), party.getId(), role, share));
    }

    private void household(UUID firmId, String name, Map<Client, HouseholdMember.Relationship> people) {
        Household h = households.save(new Household(firmId, name));
        people.forEach((c, rel) -> members.save(new HouseholdMember(h.getId(), c.getId(), firmId, rel)));
    }

    /** A well-formed but invented SA ID number for the given birth date (valid Luhn check digit). */
    public static String fakeSaId(LocalDate dob, int seed) {
        String base = String.format("%02d%02d%02d%04d08", dob.getYear() % 100, dob.getMonthValue(),
                dob.getDayOfMonth(), Math.floorMod(seed, 10000));
        for (int check = 0; check <= 9; check++) {
            String candidate = base + check;
            if (luhn(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("unreachable");
    }

    private static boolean luhn(String digits) {
        int sum = 0;
        boolean dbl = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (dbl) {
                d = d * 2 > 9 ? d * 2 - 9 : d * 2;
            }
            sum += d;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }
}
