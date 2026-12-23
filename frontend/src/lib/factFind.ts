/** Fact find types and labels. Mirrors za.selvedge.factfind.FactFindData on the server. */

export type EmploymentStatus = 'EMPLOYED' | 'SELF_EMPLOYED' | 'BUSINESS_OWNER' | 'RETIRED' | 'UNEMPLOYED' | 'STUDENT' | 'HOMEMAKER';

export interface Employment {
  status?: EmploymentStatus | null;
  occupation?: string | null;
  employer?: string | null;
  plannedRetirementAge?: number | null;
  smoker?: boolean | null;
  healthNotes?: string | null;
}

export interface Dependant {
  id: string;
  name?: string | null;
  dateOfBirth?: string | null;
  relationship?: 'CHILD' | 'SPOUSE' | 'PARENT' | 'OTHER' | null;
  supportUntilAge?: number | null;
}

export interface Income {
  id: string;
  type: string;
  description?: string | null;
  grossMonthly?: number | null;
  netMonthly?: number | null;
}

export interface Expense {
  id: string;
  category: string;
  description?: string | null;
  monthly?: number | null;
}

export interface Asset {
  id: string;
  type: string;
  description?: string | null;
  provider?: string | null;
  value?: number | null;
  monthlyContribution?: number | null;
}

export interface Liability {
  id: string;
  type: string;
  lender?: string | null;
  balance?: number | null;
  monthlyRepayment?: number | null;
  interestRate?: number | null;
}

export interface Cover {
  id: string;
  type: string;
  provider?: string | null;
  policyNumber?: string | null;
  coverAmount?: number | null;
  monthlyPremium?: number | null;
}

export interface Goal {
  id: string;
  type: string;
  description?: string | null;
  targetAmount?: number | null;
  targetDate?: string | null;
  priority?: 'HIGH' | 'MEDIUM' | 'LOW' | null;
}

export interface Estate {
  hasWill?: boolean | null;
  willLastUpdated?: string | null;
  willHeldBy?: string | null;
  executor?: string | null;
  notes?: string | null;
}

export interface FactFindData {
  employment: Employment;
  dependants: Dependant[];
  income: Income[];
  expenses: Expense[];
  assets: Asset[];
  liabilities: Liability[];
  cover: Cover[];
  goals: Goal[];
  estate: Estate;
  clientNotes?: string | null;
}

export interface Summary {
  grossMonthlyIncome: number;
  netMonthlyIncome: number;
  livingExpenses: number;
  debtRepayments: number;
  insurancePremiums: number;
  savingsContributions: number;
  totalOutgoings: number;
  monthlySurplus: number;
  totalAssets: number;
  retirementAssets: number;
  totalLiabilities: number;
  netWorth: number;
  coverByType: Record<string, number>;
  missing: string[];
  observations: string[];
}

export interface VersionInfo {
  versionNo: number;
  completedAt: string;
  completedByName?: string;
  note?: string;
}

export interface FactFindDraft {
  id: string;
  clientId: string;
  data: FactFindData;
  summary: Summary;
  lockVersion: number;
  latestVersionNo: number;
  changedSinceVersion: boolean;
  updatedAt: string;
  updatedByName?: string;
  versions: VersionInfo[];
}

export interface FactFindVersion {
  versionNo: number;
  data: FactFindData;
  summary: Summary;
  calculatorVersion: string;
  note?: string;
  completedAt: string;
  completedByName?: string;
}

export const employmentLabels: Record<EmploymentStatus, string> = {
  EMPLOYED: 'Employed',
  SELF_EMPLOYED: 'Self-employed',
  BUSINESS_OWNER: 'Business owner',
  RETIRED: 'Retired',
  UNEMPLOYED: 'Not working',
  STUDENT: 'Student',
  HOMEMAKER: 'Homemaker',
};

export const dependantLabels = { CHILD: 'Child', SPOUSE: 'Spouse', PARENT: 'Parent', OTHER: 'Other' };

export const incomeLabels: Record<string, string> = {
  SALARY: 'Salary',
  BONUS: 'Bonus (monthly average)',
  COMMISSION: 'Commission',
  BUSINESS: 'Business income',
  RENTAL: 'Rental income',
  PENSION: 'Pension',
  ANNUITY: 'Annuity',
  INVESTMENT: 'Investment income',
  MAINTENANCE: 'Maintenance received',
  OTHER: 'Other',
};

export const expenseLabels: Record<string, string> = {
  HOUSING: 'Housing (rent, levies, rates)',
  UTILITIES: 'Utilities',
  GROCERIES: 'Groceries',
  TRANSPORT: 'Transport and fuel',
  EDUCATION: 'School and university fees',
  MEDICAL: 'Medical (out of pocket)',
  HOUSEHOLD_STAFF: 'Household staff',
  COMMUNICATION: 'Phone and internet',
  ENTERTAINMENT: 'Entertainment',
  CLOTHING: 'Clothing',
  DONATIONS: 'Donations',
  SUPPORT_OF_FAMILY: 'Support of family',
  OTHER: 'Other',
};

export const assetLabels: Record<string, string> = {
  PRIMARY_RESIDENCE: 'Primary residence',
  OTHER_PROPERTY: 'Other property',
  VEHICLE: 'Vehicle',
  CASH: 'Cash and savings',
  PENSION_FUND: 'Pension fund',
  PROVIDENT_FUND: 'Provident fund',
  PRESERVATION_FUND: 'Preservation fund',
  RETIREMENT_ANNUITY: 'Retirement annuity',
  LIVING_ANNUITY: 'Living annuity',
  TAX_FREE_SAVINGS: 'Tax-free savings',
  UNIT_TRUSTS: 'Unit trusts',
  SHARES: 'Shares',
  ENDOWMENT: 'Endowment',
  BUSINESS_INTEREST: 'Business interest',
  OFFSHORE: 'Offshore investment',
  OTHER: 'Other',
};

export const liabilityLabels: Record<string, string> = {
  HOME_LOAN: 'Home loan',
  VEHICLE_FINANCE: 'Vehicle finance',
  CREDIT_CARD: 'Credit card',
  PERSONAL_LOAN: 'Personal loan',
  OVERDRAFT: 'Overdraft',
  STUDENT_LOAN: 'Student loan',
  OTHER: 'Other',
};

export const coverLabels: Record<string, string> = {
  LIFE: 'Life',
  LUMP_SUM_DISABILITY: 'Lump-sum disability',
  INCOME_PROTECTION: 'Income protection (monthly)',
  CRITICAL_ILLNESS: 'Critical illness',
  FUNERAL: 'Funeral',
  MEDICAL_AID: 'Medical aid',
  GAP_COVER: 'Gap cover',
  SHORT_TERM: 'Short-term (home, car)',
  OTHER: 'Other',
};

export const goalLabels: Record<string, string> = {
  RETIREMENT: 'Retirement',
  EDUCATION: 'Education',
  EMERGENCY_FUND: 'Emergency fund',
  PROPERTY: 'Property',
  DEBT_FREEDOM: 'Pay off debt',
  ESTATE: 'Estate and legacy',
  TRAVEL: 'Travel',
  OTHER: 'Other',
};

export const priorityLabels = { HIGH: 'High', MEDIUM: 'Medium', LOW: 'Low' };

const rand = new Intl.NumberFormat('en-ZA', { style: 'currency', currency: 'ZAR', maximumFractionDigits: 0 });

export function formatRand(value?: number | null): string {
  if (value === null || value === undefined) return '—';
  return rand.format(value);
}

export function newId(): string {
  return crypto.randomUUID();
}
