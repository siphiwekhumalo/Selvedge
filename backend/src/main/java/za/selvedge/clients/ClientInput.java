package za.selvedge.clients;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Fields a user may set on a client. {@code version} is required when updating. */
public record ClientInput(
        Client.Status status,
        @Size(max = 20) String title,
        @NotBlank(message = "First name is required.") @Size(max = 100) String firstName,
        @Size(max = 200) String middleNames,
        @NotBlank(message = "Last name is required.") @Size(max = 100) String lastName,
        @Size(max = 100) String preferredName,
        Client.IdType idType,
        @Size(max = 30) String idNumber,
        LocalDate dateOfBirth,
        @Pattern(regexp = "^$|^\\d{10}$", message = "An SA income tax number has 10 digits.") String taxNumber,
        @Email(message = "Enter a valid email address.") @Size(max = 200) String email,
        @Pattern(regexp = "^$|^\\+?[0-9 ]{9,15}$", message = "Enter a valid phone number.") String mobile,
        Client.MaritalStatus maritalStatus,
        UUID adviserId,
        Long version) {
}
