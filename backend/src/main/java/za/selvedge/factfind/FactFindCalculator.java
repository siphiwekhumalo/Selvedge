package za.selvedge.factfind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import za.selvedge.factfind.FactFindData.AssetType;
import za.selvedge.factfind.FactFindData.CoverType;
import za.selvedge.factfind.FactFindData.EmploymentStatus;

/**
 * Totals, completeness and plain observations for a fact find. Pure and deterministic, so a
 * completed version's summary can be reproduced. Change {@link #VERSION} whenever a rule changes.
 */
public final class FactFindCalculator {

    public static final String VERSION = "2027.1";

    static final Set<AssetType> RETIREMENT_ASSETS = EnumSet.of(AssetType.PENSION_FUND, AssetType.PROVIDENT_FUND,
            AssetType.PRESERVATION_FUND, AssetType.RETIREMENT_ANNUITY, AssetType.LIVING_ANNUITY);

    static final Set<EmploymentStatus> NO_INCOME_EXPECTED = EnumSet.of(EmploymentStatus.UNEMPLOYED,
            EmploymentStatus.STUDENT, EmploymentStatus.HOMEMAKER);

    private FactFindCalculator() {
    }

    public record Summary(
            BigDecimal grossMonthlyIncome,
            BigDecimal netMonthlyIncome,
            BigDecimal livingExpenses,
            BigDecimal debtRepayments,
            BigDecimal insurancePremiums,
            BigDecimal savingsContributions,
            BigDecimal totalOutgoings,
            BigDecimal monthlySurplus,
            BigDecimal totalAssets,
            BigDecimal retirementAssets,
            BigDecimal totalLiabilities,
            BigDecimal netWorth,
            Map<CoverType, BigDecimal> coverByType,
            /** What must be captured before the fact find can be completed. */
            List<String> missing,
            /** Factual points for the adviser to consider. Not advice. */
            List<String> observations) {
    }

    public static Summary summarise(FactFindData d, LocalDate today) {
        BigDecimal gross = sum(d.income(), FactFindData.Income::grossMonthly);
        BigDecimal net = sum(d.income(), FactFindData.Income::netMonthly);
        BigDecimal living = sum(d.expenses(), FactFindData.Expense::monthly);
        BigDecimal debt = sum(d.liabilities(), FactFindData.Liability::monthlyRepayment);
        BigDecimal premiums = sum(d.cover(), FactFindData.Cover::monthlyPremium);
        BigDecimal savings = sum(d.assets(), FactFindData.Asset::monthlyContribution);
        BigDecimal outgoings = living.add(debt).add(premiums).add(savings);
        BigDecimal surplus = net.subtract(outgoings);

        BigDecimal assets = sum(d.assets(), FactFindData.Asset::value);
        BigDecimal retirement = sum(d.assets().stream().filter(a -> RETIREMENT_ASSETS.contains(a.type())).toList(),
                FactFindData.Asset::value);
        BigDecimal liabilities = sum(d.liabilities(), FactFindData.Liability::balance);

        Map<CoverType, BigDecimal> cover = new EnumMap<>(CoverType.class);
        for (FactFindData.Cover c : d.cover()) {
            cover.merge(c.type(), nz(c.coverAmount()), BigDecimal::add);
        }

        return new Summary(gross, net, living, debt, premiums, savings, outgoings, surplus, assets, retirement,
                liabilities, assets.subtract(liabilities), cover, missing(d), observations(d, today, surplus, cover));
    }

    static List<String> missing(FactFindData d) {
        List<String> missing = new ArrayList<>();
        EmploymentStatus status = d.employment().status();
        if (status == null) {
            missing.add("Employment status");
        }
        if (d.employment().smoker() == null) {
            missing.add("Whether the client smokes");
        }
        if (d.income().isEmpty() && (status == null || !NO_INCOME_EXPECTED.contains(status))) {
            missing.add("At least one source of income");
        }
        if (d.income().stream().anyMatch(i -> i.grossMonthly() == null || i.netMonthly() == null)) {
            missing.add("Gross and net amounts for every income");
        }
        if (d.expenses().isEmpty()) {
            missing.add("Living expenses");
        }
        if (d.assets().stream().anyMatch(a -> a.value() == null)) {
            missing.add("A value for every asset");
        }
        if (d.liabilities().stream().anyMatch(l -> l.balance() == null)) {
            missing.add("An outstanding balance for every liability");
        }
        if (d.goals().isEmpty()) {
            missing.add("At least one goal");
        }
        if (d.estate().hasWill() == null) {
            missing.add("Whether the client has a will");
        }
        return missing;
    }

    static List<String> observations(FactFindData d, LocalDate today, BigDecimal surplus,
                                     Map<CoverType, BigDecimal> cover) {
        List<String> notes = new ArrayList<>();
        if (!d.income().isEmpty() && surplus.signum() < 0) {
            notes.add("Monthly outgoings exceed net income.");
        }
        boolean supportsSomeone = d.dependants().stream().anyMatch(dep -> dep.supportUntilAge() == null
                || dep.dateOfBirth() == null
                || dep.dateOfBirth().plusYears(dep.supportUntilAge()).isAfter(today));
        if (supportsSomeone && !cover.containsKey(CoverType.LIFE)) {
            notes.add("The client has dependants but no life cover is recorded.");
        }
        boolean earns = d.income().stream().anyMatch(i -> i.type() == FactFindData.IncomeType.SALARY
                || i.type() == FactFindData.IncomeType.COMMISSION || i.type() == FactFindData.IncomeType.BUSINESS);
        if (earns && !cover.containsKey(CoverType.INCOME_PROTECTION)
                && !cover.containsKey(CoverType.LUMP_SUM_DISABILITY)) {
            notes.add("The client earns an income but no disability or income protection cover is recorded.");
        }
        if (Boolean.FALSE.equals(d.estate().hasWill())) {
            notes.add("The client does not have a will.");
        } else if (d.estate().willLastUpdated() != null && d.estate().willLastUpdated().isBefore(today.minusYears(5))) {
            notes.add("The will was last updated more than five years ago.");
        }
        if (!cover.containsKey(CoverType.MEDICAL_AID)) {
            notes.add("No medical aid is recorded.");
        }
        return notes;
    }

    private static <T> BigDecimal sum(List<T> items, Function<T, BigDecimal> amount) {
        return items.stream().map(amount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
