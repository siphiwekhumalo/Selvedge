-- Fact find: one living draft per client, plus immutable numbered versions.
--
-- The draft (fact_find.data) is edited freely. Completing it copies the draft and its calculated
-- summary into fact_find_version, which is append-only: it is the record of what the firm knew
-- about the client on that date, and advice will later be given against a specific version.

create table fact_find (
  id                 uuid primary key,
  firm_id            uuid        not null references firm (id),
  client_id          uuid        not null references client (id),
  data               jsonb       not null,
  latest_version_no  integer     not null default 0,
  changed_since_version boolean  not null default true,
  lock_version       bigint      not null default 0,
  created_at         timestamptz not null,
  updated_at         timestamptz not null,
  updated_by         uuid        references app_user (id)
);
create unique index fact_find_client_uq on fact_find (client_id);
create index fact_find_firm_idx on fact_find (firm_id);

create table fact_find_version (
  id                 uuid primary key,
  firm_id            uuid        not null references firm (id),
  fact_find_id       uuid        not null references fact_find (id),
  version_no         integer     not null,
  data               jsonb       not null,
  summary            jsonb       not null,
  calculator_version text        not null,   -- which calculation rules produced the summary
  note               text,
  completed_at       timestamptz not null,
  completed_by       uuid        not null references app_user (id),
  unique (fact_find_id, version_no)
);
create index fact_find_version_firm_idx on fact_find_version (firm_id);

create function reject_change() returns trigger
  language plpgsql
as $$
begin
  raise exception '% is append-only', tg_table_name;
end
$$;

create trigger fact_find_version_no_update before update or delete on fact_find_version
  for each row execute function reject_change();

alter table fact_find          enable row level security;
alter table fact_find          force  row level security;
alter table fact_find_version  enable row level security;
alter table fact_find_version  force  row level security;

create policy firm_isolation on fact_find         using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());
create policy firm_isolation on fact_find_version using (firm_id = current_firm_id()) with check (firm_id = current_firm_id());

grant select, insert, update on fact_find         to ${app_role};
grant select, insert         on fact_find_version to ${app_role};
