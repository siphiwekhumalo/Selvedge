package za.selvedge.clients;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** Checks for registration numbers and country codes. SA ID numbers are in {@link SaIdNumber}. */
public final class Identifiers {

    private static final Set<String> COUNTRIES = Locale.getISOCountries(Locale.IsoCountryCode.PART1_ALPHA2);

    /** CIPC company registration number, e.g. 2015/123456/07. */
    private static final Pattern CIPC = Pattern.compile("^(19|20)\\d{2}/\\d{6}/\\d{2}$");

    /** Master of the High Court trust reference, e.g. IT1234/2015 or IT 1234/15. */
    private static final Pattern MASTER_REF = Pattern.compile("^IT\\s?\\d{1,6}/\\d{2}(\\d{2})?$");

    private Identifiers() {
    }

    public static String normaliseCountry(String code) {
        return code == null || code.isBlank() ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean isCountry(String code) {
        return code != null && COUNTRIES.contains(code);
    }

    public static String normaliseRegistration(String number) {
        return number == null || number.isBlank() ? null : number.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /** Problem with a South African registration number, if any. Foreign numbers are not checked. */
    public static Optional<String> registrationProblem(Client.Kind kind, String number, String country) {
        if (number == null || !"ZA".equals(country)) {
            return Optional.empty();
        }
        if (kind == Client.Kind.COMPANY && !CIPC.matcher(number).matches()) {
            return Optional.of("A CIPC registration number looks like 2015/123456/07.");
        }
        if (kind == Client.Kind.TRUST && !MASTER_REF.matcher(number).matches()) {
            return Optional.of("A Master's reference looks like IT1234/2015.");
        }
        return Optional.empty();
    }
}
