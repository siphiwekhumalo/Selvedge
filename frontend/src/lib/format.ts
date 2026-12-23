import type { ClientKind, ClientStatus, IdType, MaritalStatus, PartyRole, Relationship, Role, TrustType } from './types';

export const statusLabels: Record<ClientStatus, string> = {
  PROSPECT: 'Prospect',
  ACTIVE: 'Active',
  INACTIVE: 'Inactive',
};

export const idTypeLabels: Record<IdType, string> = {
  SA_ID: 'SA ID',
  PASSPORT: 'Passport',
};

export const kindLabels: Record<ClientKind, string> = {
  INDIVIDUAL: 'Individual',
  TRUST: 'Trust',
  COMPANY: 'Company',
};

export const trustTypeLabels: Record<TrustType, string> = {
  INTER_VIVOS: 'Inter vivos (living) trust',
  TESTAMENTARY: 'Testamentary trust',
  BEWIND: 'Bewind trust',
  OTHER: 'Other',
};

export const partyRoleLabels: Record<PartyRole, string> = {
  TRUSTEE: 'Trustee',
  BENEFICIARY: 'Beneficiary',
  FOUNDER: 'Founder',
  DIRECTOR: 'Director',
  SHAREHOLDER: 'Shareholder',
  MEMBER: 'Member',
  BENEFICIAL_OWNER: 'Beneficial owner',
  AUTHORISED_SIGNATORY: 'Authorised signatory',
};

/** Roles that apply to each kind of entity; mirrors RelatedPartyService on the server. */
export const partyRolesFor: Record<'TRUST' | 'COMPANY', PartyRole[]> = {
  TRUST: ['TRUSTEE', 'BENEFICIARY', 'FOUNDER', 'BENEFICIAL_OWNER', 'AUTHORISED_SIGNATORY'],
  COMPANY: ['DIRECTOR', 'SHAREHOLDER', 'MEMBER', 'BENEFICIAL_OWNER', 'AUTHORISED_SIGNATORY'],
};

export const ownershipRoles: PartyRole[] = ['SHAREHOLDER', 'MEMBER', 'BENEFICIAL_OWNER'];

export const maritalLabels: Record<MaritalStatus, string> = {
  SINGLE: 'Single',
  MARRIED_COP: 'Married in community of property',
  MARRIED_ANC: 'Married out of community (no accrual)',
  MARRIED_ANC_ACCRUAL: 'Married out of community (with accrual)',
  CUSTOMARY: 'Customary marriage',
  LIFE_PARTNER: 'Life partner',
  DIVORCED: 'Divorced',
  WIDOWED: 'Widowed',
};

export const relationshipLabels: Record<Relationship, string> = {
  PRIMARY: 'Primary',
  SPOUSE: 'Spouse',
  LIFE_PARTNER: 'Life partner',
  DEPENDANT: 'Dependant',
  OTHER: 'Other',
};

export const roleLabels: Record<Role, string> = {
  PRACTICE_MANAGER: 'Practice manager',
  ADVISER: 'Adviser',
  PARAPLANNER: 'Paraplanner',
  COMPLIANCE: 'Compliance officer',
};

const dateFmt = new Intl.DateTimeFormat('en-ZA', { day: 'numeric', month: 'short', year: 'numeric' });
const dateTimeFmt = new Intl.DateTimeFormat('en-ZA', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

export function formatDate(iso?: string | null): string {
  if (!iso) return '—';
  const d = iso.length === 10 ? new Date(`${iso}T00:00:00`) : new Date(iso);
  return dateFmt.format(d);
}

export function formatDateTime(iso?: string | null): string {
  return iso ? dateTimeFmt.format(new Date(iso)) : '—';
}

/** Age in whole years on today's date. */
export function ageFrom(isoDate?: string | null, today = new Date()): number | null {
  if (!isoDate) return null;
  const [y, m, d] = isoDate.split('-').map(Number);
  let age = today.getFullYear() - y;
  if (today.getMonth() + 1 < m || (today.getMonth() + 1 === m && today.getDate() < d)) age--;
  return age;
}

/** "ACTION_NAME" -> "Action name" for event types without a dedicated label. */
export function humanise(code: string): string {
  const s = code.toLowerCase().replace(/_/g, ' ');
  return s.charAt(0).toUpperCase() + s.slice(1);
}

export const actionLabels: Record<string, string> = {
  CLIENT_CREATED: 'Client created',
  CLIENT_UPDATED: 'Client updated',
  CLIENT_VIEWED: 'File opened',
  CLIENT_RESTRICTED: 'Access restricted',
  CLIENT_UNRESTRICTED: 'Restriction removed',
  HOUSEHOLD_CREATED: 'Household created',
  HOUSEHOLD_UPDATED: 'Household updated',
  HOUSEHOLD_DISSOLVED: 'Household dissolved',
  HOUSEHOLD_JOINED: 'Joined household',
  HOUSEHOLD_LEFT: 'Left household',
  FACT_FIND_STARTED: 'Fact find started',
  FACT_FIND_UPDATED: 'Fact find updated',
  FACT_FIND_COMPLETED: 'Fact find completed',
  USER_SIGNED_IN: 'Signed in',
  USER_CREATED: 'User added',
  USER_UPDATED: 'User updated',
  USER_PASSWORD_CHANGED: 'Password changed',
  DEMO_DATA_SEEDED: 'Demo data created',
  POSSIBLE_DUPLICATE: 'Possible duplicate',
  LEGAL_HOLD_SET: 'Legal hold placed',
  LEGAL_HOLD_RELEASED: 'Legal hold released',
  CLIENT_ERASED: 'Personal information erased',
  RELATED_PARTY_ADDED: 'Related party added',
  RELATED_PARTY_REMOVED: 'Related party removed',
};

export function actionLabel(action: string): string {
  return actionLabels[action] ?? humanise(action);
}

export function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]!.toUpperCase())
    .join('');
}
