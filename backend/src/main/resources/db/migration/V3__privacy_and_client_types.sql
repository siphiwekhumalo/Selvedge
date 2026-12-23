-- V3: firms and users under row-level security; restricted-file leak fixes; retention and erasure;
-- client types (individuals, trusts, companies) and related parties.

-- =============================================================================================
-- 1. Firms and users under row-level security.
--    The only cross-firm read is auth_find_user(), used by sign-in. It runs as the schema owner,
--    which gets a read-only policy on app_user; the application role never does.
-- =============================================================================================

alter table firm     enable row level security;
alter table firm     force  row level security;
alter table app_user enable row level security;
alter table app_user force  row level security;

create policy firm_isolation on firm     using (id = current_firm_id())      with check (id = current_firm_id());
create policy firm_isolation on app_user using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());

do $$
begin
  execute format('create policy owner_sign_in_lookup on app_user for select to %I using (true)', current_user);
  execute format('create policy owner_firm_check on firm for select to %I using (true)', current_user);
end
$$;

create function auth_find_user(p_email text)
  returns table (id uuid, firm_id uuid, password_hash text, active boolean)
  language sql stable security definer
  set search_path = public, pg_temp
as $$
  select u.id, u.firm_id, u.password_hash, u.active from app_user u where lower(u.email) = lower(p_email)
$$;

create function any_firm_exists() returns boolean
  language sql stable security definer
  set search_path = public, pg_temp
as $$ select exists (select 1 from firm) $$;

revoke all on function auth_find_user(text) from public;
revoke all on function any_firm_exists() from public;
grant execute on function auth_find_user(text) to ${app_role};
grant execute on function any_firm_exists() to ${app_role};

-- =============================================================================================
-- 1b. Foreign keys between firm-owned tables include firm_id. Foreign key checks bypass row-level
--     security, so a single-column key would let one firm's row point at another firm's row.
-- =============================================================================================

alter table app_user  add constraint app_user_firm_id_id_key  unique (firm_id, id);
alter table client    add constraint client_firm_id_id_key    unique (firm_id, id);
alter table household add constraint household_firm_id_id_key unique (firm_id, id);
alter table fact_find add constraint fact_find_firm_id_id_key unique (firm_id, id);

alter table client drop constraint client_adviser_id_fkey;
alter table client add constraint client_adviser_fk
  foreign key (firm_id, adviser_id) references app_user (firm_id, id);

alter table client_access_grant drop constraint client_access_grant_client_id_fkey;
alter table client_access_grant drop constraint client_access_grant_user_id_fkey;
alter table client_access_grant drop constraint client_access_grant_granted_by_fkey;
alter table client_access_grant add constraint client_access_grant_client_fk
  foreign key (firm_id, client_id) references client (firm_id, id) on delete cascade;
alter table client_access_grant add constraint client_access_grant_user_fk
  foreign key (firm_id, user_id) references app_user (firm_id, id);
alter table client_access_grant add constraint client_access_grant_granted_by_fk
  foreign key (firm_id, granted_by) references app_user (firm_id, id);

alter table household_member drop constraint household_member_household_id_fkey;
alter table household_member drop constraint household_member_client_id_fkey;
alter table household_member add constraint household_member_household_fk
  foreign key (firm_id, household_id) references household (firm_id, id) on delete cascade;
alter table household_member add constraint household_member_client_fk
  foreign key (firm_id, client_id) references client (firm_id, id);

alter table fact_find drop constraint fact_find_client_id_fkey;
alter table fact_find drop constraint fact_find_updated_by_fkey;
alter table fact_find add constraint fact_find_client_fk
  foreign key (firm_id, client_id) references client (firm_id, id);
alter table fact_find add constraint fact_find_updated_by_fk
  foreign key (firm_id, updated_by) references app_user (firm_id, id);

alter table fact_find_version drop constraint fact_find_version_fact_find_id_fkey;
alter table fact_find_version drop constraint fact_find_version_completed_by_fkey;
alter table fact_find_version add constraint fact_find_version_fact_find_fk
  foreign key (firm_id, fact_find_id) references fact_find (firm_id, id);
alter table fact_find_version add constraint fact_find_version_completed_by_fk
  foreign key (firm_id, completed_by) references app_user (firm_id, id);

-- =============================================================================================
-- 2. Client types and related parties.
-- =============================================================================================

alter table client add column kind text not null default 'INDIVIDUAL'
  check (kind in ('INDIVIDUAL', 'TRUST', 'COMPANY'));
alter table client alter column first_name drop not null;
alter table client alter column last_name  drop not null;
alter table client add column nationality          text check (nationality ~ '^[A-Z]{2}$');
alter table client add column passport_country     text check (passport_country ~ '^[A-Z]{2}$');
alter table client add column legal_name           text;
alter table client add column trading_name         text;
alter table client add column registration_number  text;
alter table client add column registration_country text check (registration_country ~ '^[A-Z]{2}$');
alter table client add column trust_type           text check (trust_type in ('INTER_VIVOS', 'TESTAMENTARY', 'BEWIND', 'OTHER'));

alter table client add constraint client_names_by_kind check (
  (kind = 'INDIVIDUAL' and first_name is not null and last_name is not null)
  or (kind <> 'INDIVIDUAL' and legal_name is not null));
alter table client add constraint client_identity_by_kind check (
  (kind = 'INDIVIDUAL' and registration_number is null and trust_type is null)
  or (kind <> 'INDIVIDUAL' and id_type is null and id_number is null and date_of_birth is null
      and marital_status is null and passport_country is null));

-- Duplicate identity numbers are detected in application code, which can tell whether the
-- existing record is visible to the user. A unique index would reveal restricted files.
drop index client_id_number_uq;
create index client_id_number_idx on client (firm_id, id_number) where id_number is not null;
create index client_registration_idx on client (firm_id, registration_number) where registration_number is not null;

drop index client_search_trgm;
create index client_search_trgm on client using gin ((lower(
  coalesce(first_name, '') || ' ' || coalesce(preferred_name, '') || ' ' || coalesce(last_name, '') || ' ' ||
  coalesce(legal_name, '') || ' ' || coalesce(trading_name, ''))) gin_trgm_ops);

create table client_relationship (
  id                 uuid primary key,
  firm_id            uuid        not null references firm (id),
  entity_client_id   uuid        not null,
  related_client_id  uuid        not null,
  role               text        not null check (role in ('TRUSTEE', 'BENEFICIARY', 'FOUNDER', 'DIRECTOR',
                                   'SHAREHOLDER', 'MEMBER', 'BENEFICIAL_OWNER', 'AUTHORISED_SIGNATORY')),
  ownership_percent  numeric(5, 2) check (ownership_percent > 0 and ownership_percent <= 100),
  created_at         timestamptz not null,
  check (entity_client_id <> related_client_id),
  unique (entity_client_id, related_client_id, role),
  foreign key (firm_id, entity_client_id)  references client (firm_id, id),
  foreign key (firm_id, related_client_id) references client (firm_id, id)
);
create index client_relationship_related_idx on client_relationship (related_client_id);

alter table client_relationship enable row level security;
alter table client_relationship force  row level security;
create policy firm_isolation on client_relationship using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());
grant select, insert, delete on client_relationship to ${app_role};

-- =============================================================================================
-- 3. Audit events record which clients they concern, so events about restricted files can be
--    hidden from people who cannot open those files, and redacted when a client is erased.
-- =============================================================================================

-- Backfills run as the owner across all firms, so lift FORCE RLS for the duration.
alter table audit_event no force row level security;
alter table audit_event disable trigger audit_event_no_update;

alter table audit_event add column client_ids uuid[] not null default '{}';

update audit_event set client_ids = array[entity_id::uuid]
 where entity_type = 'CLIENT' and entity_id is not null;

update audit_event e set client_ids = coalesce((
  select array_agg(distinct k::uuid) from (
    select jsonb_object_keys(e.changes -> 'members') k where jsonb_typeof(e.changes -> 'members') = 'object'
      and not (e.changes -> 'members' ? 'from' or e.changes -> 'members' ? 'to')
    union
    select jsonb_object_keys(e.changes -> 'members' -> 'from') where jsonb_typeof(e.changes -> 'members' -> 'from') = 'object'
    union
    select jsonb_object_keys(e.changes -> 'members' -> 'to') where jsonb_typeof(e.changes -> 'members' -> 'to') = 'object'
  ) keys), '{}')
 where entity_type = 'HOUSEHOLD' and changes is not null;

alter table audit_event enable trigger audit_event_no_update;
alter table audit_event force row level security;

create index audit_event_client_ids_idx on audit_event using gin (client_ids);

-- =============================================================================================
-- 4. Retention and erasure (POPIA s14). Records are kept for the firm's retention period after
--    the relationship ends (FAIS and FICA require at least five years), unless on legal hold.
--    Erasure is the one path past the append-only rules, and only through erase_client_records().
-- =============================================================================================

alter table firm add column retention_years integer not null default 5 check (retention_years between 5 and 30);

alter table client add column relationship_ended_on date;
alter table client add column legal_hold            boolean not null default false;
alter table client add column legal_hold_reason     text;
alter table client add column erased_at             timestamptz;

alter table client no force row level security;
update client set relationship_ended_on = updated_at::date where status = 'INACTIVE';
alter table client force row level security;

-- Append-only triggers allow a change only inside erase_client_records(): the setting must be on
-- AND the statement must run as the table owner, which the application role can never become.
create or replace function audit_event_immutable() returns trigger
  language plpgsql
as $$
begin
  if current_setting('selvedge.erasing', true) = 'on'
     and current_user = (select pg_get_userbyid(relowner) from pg_class where oid = tg_relid) then
    return case when tg_op = 'DELETE' then old else new end;
  end if;
  raise exception 'audit_event is append-only';
end
$$;

create or replace function reject_change() returns trigger
  language plpgsql
as $$
begin
  if current_setting('selvedge.erasing', true) = 'on'
     and current_user = (select pg_get_userbyid(relowner) from pg_class where oid = tg_relid) then
    return case when tg_op = 'DELETE' then old else new end;
  end if;
  raise exception '% is append-only', tg_table_name;
end
$$;

-- Redacts audit events and deletes fact finds for one client of the current firm. The caller must
-- already have anonymised the client row (erased_at set); the function refuses unless the client
-- is inactive, not on legal hold and past the firm's retention period. Returns the number of fact find versions deleted.
create function erase_client_records(p_client uuid) returns integer
  language plpgsql security definer
  set search_path = public, pg_temp
as $$
declare
  v_firm uuid := current_firm_id();
  v_versions integer;
begin
  if v_firm is null then
    raise exception 'no firm in context';
  end if;
  if not exists (select 1 from client where id = p_client and firm_id = v_firm and erased_at is not null) then
    raise exception 'client is not marked as erased in this firm';
  end if;
  -- The database repeats the retention rules, so no application bug can erase early.
  if not exists (
      select 1 from client c join firm f on f.id = c.firm_id
       where c.id = p_client and c.status = 'INACTIVE' and not c.legal_hold
         and c.relationship_ended_on is not null
         and c.relationship_ended_on + make_interval(years => f.retention_years) <= current_date) then
    raise exception 'client is not past its retention period, or is on legal hold';
  end if;

  perform set_config('selvedge.erasing', 'on', true);

  update audit_event
     set summary = '[erased]', changes = null
   where firm_id = v_firm and p_client = any (client_ids) and action <> 'CLIENT_ERASED';

  delete from fact_find_version
   where firm_id = v_firm and fact_find_id in (select id from fact_find where client_id = p_client);
  get diagnostics v_versions = row_count;
  delete from fact_find where firm_id = v_firm and client_id = p_client;

  perform set_config('selvedge.erasing', 'off', true);
  return v_versions;
end
$$;

revoke all on function erase_client_records(uuid) from public;
grant execute on function erase_client_records(uuid) to ${app_role};
