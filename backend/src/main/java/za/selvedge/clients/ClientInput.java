package za.selvedge.clients;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Fields a user may set on a client. Which fields are required depends on the kind, and is checked
 * in {@link ClientService}. {@code kind} is fixed once the client exists; {@code version} is
 * required when updating.
 */
public record ClientInput(
        Client.Kind kind,
        Client.Status status,
        // Individuals
        @Size(max = 20) String title,
        @Size(max = 100) String firstName,
        @Size(max = 200) String middleNames,
        @Size(max = 100) String lastName,
        @Size(max = 100) String preferredName,
        Client.IdType idType,
        @Size(max = 30) String idNumber,
        LocalDate dateOfBirth,
        @Pattern(regexp = "^$|^[A-Za-z]{2}$", message = "Use a two-letter country code.") String nationality,
        @Pattern(regexp = "^$|^[A-Za-z]{2}$", message = "Use a two-letter country code.") String passportCountry,
        Client.MaritalStatus maritalStatus,
        // Trusts and companies
        @Size(max = 300) String legalName,
        @Size(max = 300) String tradingName,
        @Size(max = 50) String registrationNumber,
        @Pattern(regexp = "^$|^[A-Za-z]{2}$", message = "Use a two-letter country code.") String registrationCountry,
        Client.TrustType trustType,
        // Everyone
        @Pattern(regexp = "^$|^\\d{10}$", message = "An SA income tax number has 10 digits.") String taxNumber,
        @Email(message = "Enter a valid email address.") @Size(max = 200) String email,
        @Pattern(regexp = "^$|^\\+?[0-9 ]{9,15}$", message = "Enter a valid phone number.") String mobile,
        UUID adviserId,
        Long version) {
}
