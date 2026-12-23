package za.selvedge.factfind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * The content of a fact find: what the firm knows about a client's circumstances. Stored as JSON
 * so sections can grow without schema changes, but typed and validated here.
 *
 * <p>All amounts are South African rand. Monthly figures are per month; balances and values are
 * today's amounts. Living expenses exclude debt repayments, insurance premiums and savings
 * contributions, which are captured in their own sections so nothing is counted twice.
 */
public record FactFindData(
        @Valid Employment employment,
        @Valid @Size(max = 30) List<Dependant> dependants,
        @Valid @Size(max = 50) List<Income> income,
        @Valid @Size(max = 100) List<Expense> expenses,
        @Valid @Size(max = 100) List<Asset> assets,
        @Valid @Size(max = 50) List<Liability> liabilities,
        @Valid @Size(max = 50) List<Cover> cover,
        @Valid @Size(max = 30) List<Goal> goals,
        @Valid Estate estate,
        @Size(max = 10_000) String clientNotes) {

    public FactFindData {
        employment = employment == null ? Employment.EMPTY : employment;
        dependants = dependants == null ? List.of() : List.copyOf(dependants);
        income = income == null ? List.of() : List.copyOf(income);
        expenses = expenses == null ? List.of() : List.copyOf(expenses);
        assets = assets == null ? List.of() : List.copyOf(assets);
        liabilities = liabilities == null ? List.of() : List.copyOf(liabilities);
        cover = cover == null ? List.of() : List.copyOf(cover);
        goals = goals == null ? List.of() : List.copyOf(goals);
        estate = estate == null ? Estate.EMPTY : estate;
    }

    public static FactFindData empty() {
        return new FactFindData(null, null, null, null, null, null, null, null, null, null);
    }

    public FactFindData withDependants(List<Dependant> list) {
        return new FactFindData(employment, list, income, expenses, assets, liabilities, cover, goals, estate,
                clientNotes);
    }

    // ---- Sections -------------------------------------------------------------------------

    public enum EmploymentStatus { EMPLOYED, SELF_EMPLOYED, BUSINESS_OWNER, RETIRED, UNEMPLOYED, STUDENT, HOMEMAKER }

    public record Employment(
            EmploymentStatus status,
            @Size(max = 200) String occupation,
            @Size(max = 200) String employer,
            @Min(40) @Max(80) Integer plannedRetirementAge,
            Boolean smoker,
            @Size(max = 2000) String healthNotes) {
        static final Employment EMPTY = new Employment(null, null, null, null, null, null);
    }

    public enum DependantRelationship { CHILD, SPOUSE, PARENT, OTHER }

    public record Dependant(
            @Size(max = 64) String id,
            @Size(max = 200) String name,
            LocalDate dateOfBirth,
            DependantRelationship relationship,
            @Min(0) @Max(120) Integer supportUntilAge) {
    }

    public enum IncomeType { SALARY, BONUS, COMMISSION, BUSINESS, RENTAL, PENSION, ANNUITY, INVESTMENT, MAINTENANCE, OTHER }

    public record Income(
            @Size(max = 64) String id,
            @NotNull IncomeType type,
            @Size(max = 200) String description,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal grossMonthly,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal netMonthly) {
    }

    public enum ExpenseCategory {
        HOUSING, UTILITIES, GROCERIES, TRANSPORT, EDUCATION, MEDICAL, HOUSEHOLD_STAFF, COMMUNICATION,
        ENTERTAINMENT, CLOTHING, DONATIONS, SUPPORT_OF_FAMILY, OTHER
    }

    public record Expense(
            @Size(max = 64) String id,
            @NotNull ExpenseCategory category,
            @Size(max = 200) String description,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal monthly) {
    }

    public enum AssetType {
        PRIMARY_RESIDENCE, OTHER_PROPERTY, VEHICLE, CASH, PENSION_FUND, PROVIDENT_FUND, PRESERVATION_FUND,
        RETIREMENT_ANNUITY, LIVING_ANNUITY, TAX_FREE_SAVINGS, UNIT_TRUSTS, SHARES, ENDOWMENT, BUSINESS_INTEREST,
        OFFSHORE, OTHER
    }

    public record Asset(
            @Size(max = 64) String id,
            @NotNull AssetType type,
            @Size(max = 200) String description,
            @Size(max = 200) String provider,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal value,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal monthlyContribution) {
    }

    public enum LiabilityType { HOME_LOAN, VEHICLE_FINANCE, CREDIT_CARD, PERSONAL_LOAN, OVERDRAFT, STUDENT_LOAN, OTHER }

    public record Liability(
            @Size(max = 64) String id,
            @NotNull LiabilityType type,
            @Size(max = 200) String lender,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal balance,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal monthlyRepayment,
            @PositiveOrZero @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal interestRate) {
    }

    public enum CoverType {
        LIFE, LUMP_SUM_DISABILITY, INCOME_PROTECTION, CRITICAL_ILLNESS, FUNERAL, MEDICAL_AID, GAP_COVER,
        SHORT_TERM, OTHER
    }

    public record Cover(
            @Size(max = 64) String id,
            @NotNull CoverType type,
            @Size(max = 200) String provider,
            @Size(max = 100) String policyNumber,
            /** Lump sum, or monthly benefit for income protection. */
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal coverAmount,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal monthlyPremium) {
    }

    public enum GoalType { RETIREMENT, EDUCATION, EMERGENCY_FUND, PROPERTY, DEBT_FREEDOM, ESTATE, TRAVEL, OTHER }

    public enum Priority { HIGH, MEDIUM, LOW }

    public record Goal(
            @Size(max = 64) String id,
            @NotNull GoalType type,
            @Size(max = 500) String description,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal targetAmount,
            LocalDate targetDate,
            Priority priority) {
    }

    public record Estate(
            Boolean hasWill,
            LocalDate willLastUpdated,
            @Size(max = 200) String willHeldBy,
            @Size(max = 200) String executor,
            @Size(max = 2000) String notes) {
        static final Estate EMPTY = new Estate(null, null, null, null, null);
    }
}
