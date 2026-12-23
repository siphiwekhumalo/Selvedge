-- Selvedge core record, phase 1 slice: firms, users, clients, households, access grants, audit.
--
-- Tenancy model
--   Every firm-owned row carries firm_id. Row-level security (RLS) is FORCED on those tables, and
--   policies compare firm_id with the transaction setting app.firm_id, which the application sets
--   at the start of every transaction (see TenantAwareTransactionManager). If the setting is
--   missing the comparison is NULL and no rows are visible or writable: the database fails closed.
--
--   The application connects as ${app_role}, which is not a superuser and does not own these
--   tables, so RLS cannot be bypassed from application code. Migrations run as the owner.

create extension if not exists pg_trgm;

do $$
begin
  if not exists (select 1 from pg_roles where rolname = '${app_role}') then
    create role ${app_role} nologin;
  end if;
end
$$;

create function current_firm_id() returns uuid
  language sql stable
as $$ select nullif(current_setting('app.firm_id', true), '')::uuid $$;

-- ---------------------------------------------------------------------------------------------
-- Firms and users. Not under RLS: sign-in must find a user before the firm is known.
-- Application code always filters these tables by firm.
-- ---------------------------------------------------------------------------------------------

create table firm (
  id            uuid primary key,
  name          text        not null,
  fsp_number    text,                               -- FSCA financial services provider number
  created_at    timestamptz not null default now()
);

create table app_user (
  id             uuid primary key,
  firm_id        uuid        not null references firm (id),
  email          text        not null,
  full_name      text        not null,
  role           text        not null check (role in ('PRACTICE_MANAGER', 'ADVISER', 'PARAPLANNER', 'COMPLIANCE')),
  password_hash  text        not null,
  active         boolean     not null default true,
  created_at     timestamptz not null default now(),
  last_login_at  timestamptz
);
create unique index app_user_email_uq on app_user (lower(email));
create index app_user_firm_idx on app_user (firm_id);

-- ---------------------------------------------------------------------------------------------
-- Clients: the natural person at the centre of the shared record.
-- ---------------------------------------------------------------------------------------------

create table client (
  id              uuid primary key,
  firm_id         uuid        not null references firm (id),
  status          text        not null default 'PROSPECT' check (status in ('PROSPECT', 'ACTIVE', 'INACTIVE')),
  title           text,
  first_name      text        not null,
  middle_names    text,
  last_name       text        not null,
  preferred_name  text,
  id_type         text        check (id_type in ('SA_ID', 'PASSPORT')),
  id_number       text,
  date_of_birth   date,
  tax_number      text,
  email           text,
  mobile          text,
  marital_status  text        check (marital_status in ('SINGLE', 'MARRIED_COP', 'MARRIED_ANC', 'MARRIED_ANC_ACCRUAL', 'CUSTOMARY', 'LIFE_PARTNER', 'DIVORCED', 'WIDOWED')),
  adviser_id      uuid        references app_user (id),
  restricted      boolean     not null default false,
  version         bigint      not null default 0,
  created_at      timestamptz not null default now(),
  updated_at      timestamptz not null default now()
);
create index client_firm_idx on client (firm_id);
create index client_adviser_idx on client (adviser_id);
create unique index client_id_number_uq on client (firm_id, id_type, id_number) where id_number is not null;
create index client_search_trgm on client
  using gin ((lower(first_name || ' ' || coalesce(preferred_name, '') || ' ' || last_name)) gin_trgm_ops);

-- Who, besides the client's adviser and compliance, may open a restricted client file.
create table client_access_grant (
  client_id   uuid        not null references client (id) on delete cascade,
  user_id     uuid        not null references app_user (id),
  firm_id     uuid        not null references firm (id),
  granted_by  uuid        not null references app_user (id),
  granted_at  timestamptz not null default now(),
  primary key (client_id, user_id)
);

-- ---------------------------------------------------------------------------------------------
-- Households: clients who are advised together (spouses, dependants).
-- ---------------------------------------------------------------------------------------------

create table household (
  id          uuid primary key,
  firm_id     uuid        not null references firm (id),
  name        text        not null,
  version     bigint      not null default 0,
  created_at  timestamptz not null default now()
);
create index household_firm_idx on household (firm_id);

create table household_member (
  household_id  uuid not null references household (id) on delete cascade,
  client_id     uuid not null references client (id),
  firm_id       uuid not null references firm (id),
  relationship  text not null check (relationship in ('PRIMARY', 'SPOUSE', 'LIFE_PARTNER', 'DEPENDANT', 'OTHER')),
  primary key (household_id, client_id)
);
create unique index household_member_one_household on household_member (client_id);
create unique index household_one_primary on household_member (household_id) where relationship = 'PRIMARY';

-- ---------------------------------------------------------------------------------------------
-- Audit log: append-only. The application role may only insert and read.
-- ---------------------------------------------------------------------------------------------

create table audit_event (
  id             bigint generated always as identity primary key,
  firm_id        uuid        not null references firm (id),
  occurred_at    timestamptz not null default now(),
  actor_user_id  uuid,
  actor_name     text,
  action         text        not null,
  entity_type    text        not null,
  entity_id      text,
  summary        text        not null,
  changes        jsonb
);
create index audit_event_firm_time_idx on audit_event (firm_id, occurred_at desc);
create index audit_event_entity_idx on audit_event (firm_id, entity_type, entity_id);

create function audit_event_immutable() returns trigger
  language plpgsql
as $$
begin
  raise exception 'audit_event is append-only';
end
$$;

create trigger audit_event_no_update before update or delete on audit_event
  for each row execute function audit_event_immutable();

-- ---------------------------------------------------------------------------------------------
-- Row-level security on every firm-owned table.
-- ---------------------------------------------------------------------------------------------

alter table client               enable row level security;
alter table client               force  row level security;
alter table client_access_grant  enable row level security;
alter table client_access_grant  force  row level security;
alter table household            enable row level security;
alter table household            force  row level security;
alter table household_member     enable row level security;
alter table household_member     force  row level security;
alter table audit_event          enable row level security;
alter table audit_event          force  row level security;

create policy firm_isolation on client              using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());
create policy firm_isolation on client_access_grant using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());
create policy firm_isolation on household           using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());
create policy firm_isolation on household_member    using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());
create policy firm_isolation on audit_event         using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());

-- ---------------------------------------------------------------------------------------------
-- Application role grants.
-- ---------------------------------------------------------------------------------------------

grant usage on schema public to ${app_role};
grant select, insert, update          on firm, app_user                         to ${app_role};
grant select, insert, update, delete  on client, client_access_grant            to ${app_role};
grant select, insert, update, delete  on household, household_member           to ${app_role};
grant select, insert                  on audit_event                            to ${app_role};
grant execute on function current_firm_id() to ${app_role};
