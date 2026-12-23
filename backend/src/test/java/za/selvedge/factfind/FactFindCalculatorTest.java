package za.selvedge.factfind;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import za.selvedge.factfind.FactFindCalculator.Summary;
import za.selvedge.factfind.FactFindData.Asset;
import za.selvedge.factfind.FactFindData.AssetType;
import za.selvedge.factfind.FactFindData.Cover;
import za.selvedge.factfind.FactFindData.CoverType;
import za.selvedge.factfind.FactFindData.Dependant;
import za.selvedge.factfind.FactFindData.Employment;
import za.selvedge.factfind.FactFindData.EmploymentStatus;
import za.selvedge.factfind.FactFindData.Estate;
import za.selvedge.factfind.FactFindData.Expense;
import za.selvedge.factfind.FactFindData.ExpenseCategory;
import za.selvedge.factfind.FactFindData.Goal;
import za.selvedge.factfind.FactFindData.GoalType;
import za.selvedge.factfind.FactFindData.Income;
import za.selvedge.factfind.FactFindData.IncomeType;
import za.selvedge.factfind.FactFindData.Liability;
import za.selvedge.factfind.FactFindData.LiabilityType;

/** Reviewed test cases for the fact find calculations. A change here needs a new VERSION. */
class FactFindCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 5, 1);

    static BigDecimal r(String s) {
        return new BigDecimal(s);
    }

    static FactFindData complete() {
        return new FactFindData(
                new Employment(EmploymentStatus.EMPLOYED, "Engineer", "Acme", 65, false, null),
                List.of(new Dependant("d1", "Lwazi", LocalDate.of(2015, 1, 1), FactFindData.DependantRelationship.CHILD, 23)),
                List.of(new Income("i1", IncomeType.SALARY, "Salary", r("60000"), r("42000")),
                        new Income("i2", IncomeType.RENTAL, "Flat", r("8000"), r("8000"))),
                List.of(new Expense("e1", ExpenseCategory.GROCERIES, null, r("6000")),
                        new Expense("e2", ExpenseCategory.EDUCATION, null, r("4500.50"))),
                List.of(new Asset("a1", AssetType.PRIMARY_RESIDENCE, "Home", null, r("2400000"), null),
                        new Asset("a2", AssetType.RETIREMENT_ANNUITY, "RA", "Provider", r("850000"), r("3000")),
                        new Asset("a3", AssetType.PENSION_FUND, "Employer fund", null, r("1200000"), r("4500")),
                        new Asset("a4", AssetType.TAX_FREE_SAVINGS, "TFSA", null, r("150000"), r("3000"))),
                List.of(new Liability("l1", LiabilityType.HOME_LOAN, "Bank", r("1300000"), r("14500"), r("11.25")),
                        new Liability("l2", LiabilityType.CREDIT_CARD, "Bank", r("12000"), r("1500"), r("20.5"))),
                List.of(new Cover("c1", CoverType.LIFE, "Insurer", null, r("3000000"), r("850")),
                        new Cover("c2", CoverType.LIFE, "Group", null, r("1000000"), r("0")),
                        new Cover("c3", CoverType.INCOME_PROTECTION, "Insurer", null, r("40000"), r("650")),
                        new Cover("c4", CoverType.MEDICAL_AID, "Scheme", null, null, r("7200"))),
                List.of(new Goal("g1", GoalType.RETIREMENT, "Retire at 65", null, LocalDate.of(2049, 1, 1), FactFindData.Priority.HIGH)),
                new Estate(true, LocalDate.of(2024, 3, 1), "Attorney", "Spouse", null),
                "Wants to retire comfortably.");
    }

    @Test
    void totalsCashFlowAndNetWorth() {
        Summary s = FactFindCalculator.summarise(complete(), TODAY);

        assertThat(s.grossMonthlyIncome()).isEqualByComparingTo("68000");
        assertThat(s.netMonthlyIncome()).isEqualByComparingTo("50000");
        assertThat(s.livingExpenses()).isEqualByComparingTo("10500.50");
        assertThat(s.debtRepayments()).isEqualByComparingTo("16000");
        assertThat(s.insurancePremiums()).isEqualByComparingTo("8700");
        assertThat(s.savingsContributions()).isEqualByComparingTo("10500");
        assertThat(s.totalOutgoings()).isEqualByComparingTo("45700.50");
        assertThat(s.monthlySurplus()).isEqualByComparingTo("4299.50");
        assertThat(s.totalAssets()).isEqualByComparingTo("4600000");
        assertThat(s.retirementAssets()).isEqualByComparingTo("2050000");
        assertThat(s.totalLiabilities()).isEqualByComparingTo("1312000");
        assertThat(s.netWorth()).isEqualByComparingTo("3288000");
        assertThat(s.coverByType().get(CoverType.LIFE)).isEqualByComparingTo("4000000");
        assertThat(s.coverByType().get(CoverType.INCOME_PROTECTION)).isEqualByComparingTo("40000");
    }

    @Test
    void aCompleteFactFindHasNothingMissingAndNoConcerns() {
        Summary s = FactFindCalculator.summarise(complete(), TODAY);
        assertThat(s.missing()).isEmpty();
        assertThat(s.observations()).isEmpty();
    }

    @Test
    void anEmptyFactFindListsEverythingRequired() {
        Summary s = FactFindCalculator.summarise(FactFindData.empty(), TODAY);
        assertThat(s.missing()).containsExactly(
                "Employment status",
                "Whether the client smokes",
                "At least one source of income",
                "Living expenses",
                "At least one goal",
                "Whether the client has a will");
        assertThat(s.netWorth()).isEqualByComparingTo("0");
    }

    @Test
    void incomeIsNotRequiredForAStudentOrHomemaker() {
        FactFindData d = new FactFindData(new Employment(EmploymentStatus.STUDENT, null, null, null, true, null),
                null, null, List.of(new Expense("e", ExpenseCategory.EDUCATION, null, r("1000"))), null, null, null,
                List.of(new Goal("g", GoalType.EDUCATION, null, null, null, null)),
                new Estate(false, null, null, null, null), null);
        assertThat(FactFindCalculator.summarise(d, TODAY).missing()).isEmpty();
    }

    @Test
    void incompleteItemsAreReported() {
        FactFindData base = complete();
        FactFindData d = new FactFindData(base.employment(), base.dependants(),
                List.of(new Income("i", IncomeType.SALARY, null, r("1000"), null)), base.expenses(),
                List.of(new Asset("a", AssetType.CASH, null, null, null, null)),
                List.of(new Liability("l", LiabilityType.OVERDRAFT, null, null, null, null)),
                base.cover(), base.goals(), base.estate(), null);
        assertThat(FactFindCalculator.summarise(d, TODAY).missing()).containsExactly(
                "Gross and net amounts for every income",
                "A value for every asset",
                "An outstanding balance for every liability");
    }

    @Test
    void observationsPointOutGapsWithoutGivingAdvice() {
        FactFindData base = complete();
        FactFindData d = new FactFindData(base.employment(), base.dependants(), base.income(),
                List.of(new Expense("e", ExpenseCategory.HOUSING, null, r("60000"))), base.assets(),
                base.liabilities(), List.of(), base.goals(),
                new Estate(true, LocalDate.of(2019, 1, 1), null, null, null), null);
        assertThat(FactFindCalculator.summarise(d, TODAY).observations()).containsExactly(
                "Monthly outgoings exceed net income.",
                "The client has dependants but no life cover is recorded.",
                "The client earns an income but no disability or income protection cover is recorded.",
                "The will was last updated more than five years ago.",
                "No medical aid is recorded.");
    }

    @Test
    void aDependantWhoseSupportHasEndedNeedsNoLifeCover() {
        FactFindData base = complete();
        FactFindData d = new FactFindData(base.employment(),
                List.of(new Dependant("d", "Adult child", LocalDate.of(1995, 1, 1), FactFindData.DependantRelationship.CHILD, 23)),
                base.income(), base.expenses(), base.assets(), base.liabilities(),
                base.cover().stream().filter(c -> c.type() != CoverType.LIFE).toList(),
                base.goals(), base.estate(), null);
        assertThat(FactFindCalculator.summarise(d, TODAY).observations())
                .doesNotContain("The client has dependants but no life cover is recorded.");
    }
}
