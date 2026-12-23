export type Role = 'PRACTICE_MANAGER' | 'ADVISER' | 'PARAPLANNER' | 'COMPLIANCE';

export type Permission =
  | 'CLIENT_READ'
  | 'CLIENT_WRITE'
  | 'CLIENT_RESTRICT'
  | 'CLIENT_READ_ALL_RESTRICTED'
  | 'HOUSEHOLD_WRITE'
  | 'FACT_FIND_COMPLETE'
  | 'AUDIT_READ'
  | 'USER_MANAGE'
  | 'RETENTION_MANAGE'
  | 'CLIENT_ERASE';

export interface Me {
  id: string;
  email: string;
  fullName: string;
  role: Role;
  roleLabel: string;
  firmId: string;
  firmName: string;
  permissions: Permission[];
}

export interface LoginResponse {
  accessToken: string;
  expiresAt: string;
  user: Me;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export type ClientStatus = 'PROSPECT' | 'ACTIVE' | 'INACTIVE';
export type IdType = 'SA_ID' | 'PASSPORT';
export type ClientKind = 'INDIVIDUAL' | 'TRUST' | 'COMPANY';
export type TrustType = 'INTER_VIVOS' | 'TESTAMENTARY' | 'BEWIND' | 'OTHER';
export type MaritalStatus =
  | 'SINGLE'
  | 'MARRIED_COP'
  | 'MARRIED_ANC'
  | 'MARRIED_ANC_ACCRUAL'
  | 'CUSTOMARY'
  | 'LIFE_PARTNER'
  | 'DIVORCED'
  | 'WIDOWED';

export interface ClientSummary {
  id: string;
  kind: ClientKind;
  displayName: string;
  firstName?: string;
  lastName?: string;
  legalName?: string;
  registrationNumber?: string;
  status: ClientStatus;
  dateOfBirth?: string;
  email?: string;
  mobile?: string;
  adviserId?: string;
  adviserName?: string;
  restricted: boolean;
  legalHold: boolean;
  relationshipEndedOn?: string;
}

export interface AccessGrant {
  userId: string;
  fullName?: string;
  grantedAt: string;
}

export interface Retention {
  retentionYears: number;
  relationshipEndedOn?: string;
  retainUntil?: string;
  erasable: boolean;
  reason?: string;
  legalHold: boolean;
  legalHoldReason?: string;
  erasedAt?: string;
}

export interface ClientDetail {
  id: string;
  kind: ClientKind;
  displayName: string;
  status: ClientStatus;
  title?: string;
  firstName?: string;
  middleNames?: string;
  lastName?: string;
  preferredName?: string;
  idType?: IdType;
  idNumber?: string;
  dateOfBirth?: string;
  nationality?: string;
  passportCountry?: string;
  legalName?: string;
  tradingName?: string;
  registrationNumber?: string;
  registrationCountry?: string;
  trustType?: TrustType;
  taxNumber?: string;
  email?: string;
  mobile?: string;
  maritalStatus?: MaritalStatus;
  adviserId?: string;
  adviserName?: string;
  restricted: boolean;
  access: AccessGrant[];
  retention: Retention;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface ClientInput {
  kind?: ClientKind;
  status?: ClientStatus;
  title?: string;
  firstName?: string;
  middleNames?: string;
  lastName?: string;
  preferredName?: string;
  idType?: IdType;
  idNumber?: string;
  dateOfBirth?: string;
  nationality?: string;
  passportCountry?: string;
  legalName?: string;
  tradingName?: string;
  registrationNumber?: string;
  registrationCountry?: string;
  trustType?: TrustType;
  taxNumber?: string;
  email?: string;
  mobile?: string;
  maritalStatus?: MaritalStatus;
  adviserId?: string;
  version?: number;
}

export type Relationship = 'PRIMARY' | 'SPOUSE' | 'LIFE_PARTNER' | 'DEPENDANT' | 'OTHER';

export interface HouseholdMember {
  clientId: string;
  relationship: Relationship;
  displayName: string;
}

export interface Household {
  id: string;
  name: string;
  version: number;
  members: HouseholdMember[];
}

export type PartyRole =
  | 'TRUSTEE'
  | 'BENEFICIARY'
  | 'FOUNDER'
  | 'DIRECTOR'
  | 'SHAREHOLDER'
  | 'MEMBER'
  | 'BENEFICIAL_OWNER'
  | 'AUTHORISED_SIGNATORY';

export interface RelatedParty {
  id: string;
  role: PartyRole;
  ownershipPercent?: number;
  otherClientId: string;
  otherDisplayName: string;
  otherKind: ClientKind;
}

export interface AuditEvent {
  id: number;
  occurredAt: string;
  actorUserId?: string;
  actorName?: string;
  action: string;
  entityType: string;
  entityId?: string;
  summary: string;
  changes?: Record<string, unknown>;
}

export interface User {
  id: string;
  email: string;
  fullName: string;
  role: Role;
  roleLabel: string;
  active: boolean;
  lastLoginAt?: string;
}
