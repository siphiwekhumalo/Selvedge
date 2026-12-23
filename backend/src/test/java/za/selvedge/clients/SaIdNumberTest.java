package za.selvedge.clients;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import za.selvedge.dev.DemoDataSeeder;

class SaIdNumberTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 4, 1);

    @Test
    void acceptsAWellFormedNumber() {
        assertThat(SaIdNumber.problem("8001015009087", TODAY)).isEmpty();
        assertThat(SaIdNumber.dateOfBirth("8001015009087", TODAY)).contains(LocalDate.of(1980, 1, 1));
    }

    @Test
    void rejectsWrongLengthOrLetters() {
        assertThat(SaIdNumber.problem("800101500908", TODAY)).isPresent();
        assertThat(SaIdNumber.problem("80010150090A7", TODAY)).isPresent();
    }

    @Test
    void rejectsABadCheckDigit() {
        assertThat(SaIdNumber.problem("8001015009088", TODAY)).get().asString().contains("check digit");
    }

    @Test
    void rejectsAnImpossibleDate() {
        assertThat(SaIdNumber.problem("8013015009087", TODAY)).get().asString().contains("date of birth");
    }

    @Test
    void rejectsABadCitizenshipDigit() {
        String id = DemoDataSeeder.fakeSaId(LocalDate.of(1980, 1, 1), 1234);
        String bad = id.substring(0, 10) + "5" + id.substring(11);
        assertThat(SaIdNumber.problem(bad, TODAY)).isPresent();
    }

    @Test
    void readsTwoDigitYearsRelativeToToday() {
        assertThat(SaIdNumber.dateOfBirth(DemoDataSeeder.fakeSaId(LocalDate.of(2010, 5, 5), 1), TODAY))
                .contains(LocalDate.of(2010, 5, 5));
        assertThat(SaIdNumber.dateOfBirth(DemoDataSeeder.fakeSaId(LocalDate.of(1945, 5, 5), 1), TODAY))
                .contains(LocalDate.of(1945, 5, 5));
    }

    @Test
    void generatedDemoNumbersAreValid() {
        for (int seed = 0; seed < 200; seed++) {
            String id = DemoDataSeeder.fakeSaId(LocalDate.of(1970 + seed % 40, 1 + seed % 12, 1 + seed % 28), seed);
            assertThat(SaIdNumber.problem(id, TODAY)).as(id).isEmpty();
        }
    }
}
