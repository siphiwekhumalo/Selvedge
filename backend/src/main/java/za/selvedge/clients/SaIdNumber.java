package za.selvedge.clients;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;

/**
 * South African identity number: YYMMDD SSSS C A Z (13 digits).
 * Digits 1-6 are the date of birth, digit 11 is citizenship (0 citizen, 1 permanent resident),
 * and digit 13 is a Luhn check digit.
 */
public final class SaIdNumber {

    private SaIdNumber() {
    }

    /** Returns an explanation if the number is invalid, or empty if it is valid. */
    public static Optional<String> problem(String idNumber, LocalDate today) {
        if (idNumber == null || !idNumber.matches("\\d{13}")) {
            return Optional.of("An SA ID number has 13 digits.");
        }
        if (dateOfBirth(idNumber, today).isEmpty()) {
            return Optional.of("The first six digits of the ID number are not a valid date of birth.");
        }
        char citizenship = idNumber.charAt(10);
        if (citizenship != '0' && citizenship != '1') {
            return Optional.of("The 11th digit of an SA ID number must be 0 or 1.");
        }
        if (!luhnValid(idNumber)) {
            return Optional.of("The ID number's check digit is wrong. Check for a typing error.");
        }
        return Optional.empty();
    }

    /** Date of birth from the first six digits. Two-digit years later than this year are 19xx. */
    public static Optional<LocalDate> dateOfBirth(String idNumber, LocalDate today) {
        try {
            int yy = Integer.parseInt(idNumber.substring(0, 2));
            int month = Integer.parseInt(idNumber.substring(2, 4));
            int day = Integer.parseInt(idNumber.substring(4, 6));
            int century = yy > today.getYear() % 100 ? 1900 : 2000;
            LocalDate dob = LocalDate.of(century + yy, month, day);
            return dob.isAfter(today) ? Optional.empty() : Optional.of(dob);
        } catch (DateTimeException | NumberFormatException | IndexOutOfBoundsException e) {
            return Optional.empty();
        }
    }

    static boolean luhnValid(String digits) {
        int sum = 0;
        boolean doubleIt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }
}
