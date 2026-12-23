export type Role = 'PRACTICE_MANAGER' | 'ADVISER' | 'PARAPLANNER' | 'COMPLIANCE';

export type Permission =
  | 'CLIENT_READ'
  | 'CLIENT_WRITE'
  | 'CLIENT_RESTRICT'
  | 'CLIENT_READ_ALL_RESTRICTED'
  | 'HOUSEHOLD_WRITE'
  | 'FACT_FIND_COMPLETE'
  | 'AUDIT_READ'
  | 'USER_MANAGE';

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
  displayName: string;
  firstName: string;
  lastName: string;
  status: ClientStatus;
  dateOfBirth?: string;
  email?: string;
  mobile?: string;
  adviserId?: string;
  adviserName?: string;
  restricted: boolean;
}

export interface AccessGrant {
  userId: string;
  fullName?: string;
  grantedAt: string;
}

export interface ClientDetail {
  id: string;
  displayName: string;
  status: ClientStatus;
  title?: string;
  firstName: string;
  middleNames?: string;
  lastName: string;
  preferredName?: string;
  idType?: IdType;
  idNumber?: string;
  dateOfBirth?: string;
  taxNumber?: string;
  email?: string;
  mobile?: string;
  maritalStatus?: MaritalStatus;
  adviserId?: string;
  adviserName?: string;
  restricted: boolean;
  access: AccessGrant[];
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface ClientInput {
  status?: ClientStatus;
  title?: string;
  firstName: string;
  middleNames?: string;
  lastName: string;
  preferredName?: string;
  idType?: IdType;
  idNumber?: string;
  dateOfBirth?: string;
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
  visible: boolean;
}

export interface Household {
  id: string;
  name: string;
  version: number;
  members: HouseholdMember[];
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
