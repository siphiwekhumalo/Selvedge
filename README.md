# Selvedge

Practice software for South African financial advice firms. This repository holds the first
slice of **Selvedge Advice** (roadmap phase 1, April 2027): the shared client record that every
later product (Wealth, Markets, Trade, Lend) builds on.

## What works today

| Area | What a firm can do |
|---|---|
| Client records | Individuals, trusts and companies. Create, search (name, email, ID or registration number) and edit client files. SA ID numbers are checked (date, citizenship digit, Luhn check digit) and the date of birth is taken from the ID. Foreign nationals are recorded with a passport and issuing country. Trusts carry the Master's reference (e.g. `IT 1234/2015`) and trust type; companies their CIPC number (e.g. `2015/123456/07`); foreign entities any number with a country of registration. Stale edits are rejected. |
| Related parties | Link people (or other entities) to a trust or company as trustee, beneficiary, founder, director, shareholder, member, beneficial owner or authorised signatory, with an ownership share where it applies. A person's file lists the trusts and companies they are linked to. |
| Households | Group individuals as primary, spouse, life partner or dependant. One primary per household; a client belongs to one household at a time. Trusts and companies use related parties instead. |
| Roles and permissions | Practice manager, adviser, paraplanner and compliance officer. Code checks permissions, never role names. A deactivated user or changed role takes effect on the next request. |
| Restricted files | An adviser can restrict a client file (e.g. a staff member's own file). Only the adviser, compliance and named colleagues can open it. For everyone else it is left out entirely, not masked: from search, households, related parties and the audit log. A duplicate ID number on a hidden file is not reported to the user; it is allowed and flagged to compliance as a possible duplicate. |
| Retention and erasure | Each firm sets a retention period (5 years by default, 5 to 30). When a client becomes inactive the end date is recorded. Practice managers and compliance can place a legal hold. Once the period has passed with no hold, a practice manager can erase the client: the record becomes an anonymous placeholder, fact finds are deleted, household and related-party links are removed, and every audit entry about the client is blanked. One entry records that the erasure happened, by whom and when. |
| Fact find | One living draft per client: employment and health, dependants (pre-filled from the household), income, living expenses, assets, liabilities, cover, goals, estate and the client's own words. The server calculates cash flow, net worth and cover, lists what is still missing, and notes gaps to discuss. Paraplanners prepare; an adviser completes it into a numbered version that can never be changed, with its summary and calculator version frozen alongside. |
| Audit log | Every change, every opened client file and every sign-in, with field-by-field before and after values. Entries cannot be edited or deleted, except by the erasure function. |
| Firm separation | Each firm's data, including its users, is isolated by Postgres row-level security, not only by application code. |

Gate 1 measure from the roadmap this covers: *"A firm can create, search and restrict client files."*

## Run it

You need Docker. No local Java is required.

```bash
cd selvedge   # the folder with docker-compose.yml
docker compose up -d --build
```

Open http://localhost:8088. A fictional demo practice, Kloof Street Advisory, is created on first
start. Every account uses the password `selvedge-demo-2027`:

| Email | Role |
|---|---|
| thandi@kloofstreet.example | Practice manager |
| pieter@kloofstreet.example | Adviser (owns the restricted file "Gerrit Steyn") |
| ayesha@kloofstreet.example | Adviser |
| sipho@kloofstreet.example | Paraplanner |
| lerato@kloofstreet.example | Compliance officer |

Host ports default to 8088 (web), 8080 (API) and 5442 (Postgres). Override them with
`SELVEDGE_WEB_PORT`, `SELVEDGE_API_PORT` and `SELVEDGE_DB_PORT`.

### Developing

```bash
docker compose up -d --build db api       # Postgres and the API on :8080
cd frontend && npm install && npm run dev # http://localhost:5173 with hot reload; proxies /api to :8080
```

After a backend change, run `docker compose up -d --build api`. With JDK 21 and Maven installed you
can instead run `mvn spring-boot:run` in `backend/`; it connects to the compose database on port 5442.
`backend/mvnd.sh` runs any Maven goal in Docker for machines without Java.

### Tests

```bash
cd backend && ./mvnd.sh verify    # 58 tests: unit, plus integration tests against real Postgres
cd frontend && npm test && npm run typecheck
```

The integration tests connect as the same non-owner database role as production, so they prove
that row-level security, the append-only audit log and restricted-file rules hold in the database.

## How it is built

```
backend/    Java 21, Spring Boot 4.1 (Spring Framework 7, Hibernate 7, Jackson 3), one modular application
  platform/tenancy   firm context and the transaction manager that sets it in Postgres
  platform/security  roles, permissions, signed access tokens
  platform/audit     append-only audit trail
  identity/          firms, users, sign-in
  clients/           the client record, client types, related parties, restricted files,
                     identity validation, retention and erasure
  households/        households and membership
  factfind/          the fact find draft, versions and calculator
frontend/   React 19, TypeScript, Vite. No UI framework; styles in src/styles.css
infra/      database initialisation for local Docker
```

Decisions worth knowing before changing anything:

- **Firm separation is in the database.** Every firm-owned table has a `firm_id` column and a
  forced row-level security policy. `TenantAwareTransactionManager` runs
  `set_config('app.firm_id', …, true)` at the start of each transaction. With no firm set, no
  rows are visible. The application connects as `selvedge_app`, which owns no tables and is not a
  superuser. Migrations run as `selvedge_owner`.
- **New firm-owned tables must** add `firm_id`, enable and force RLS, add the `firm_isolation`
  policy and grant only what the app role needs. Copy the pattern in `V1__core_record.sql`.
- **Audit in the same transaction.** `AuditService.write` requires an open transaction, so a
  change and its audit record commit together. The app role has no `UPDATE` or `DELETE` on
  `audit_event`, and a trigger blocks both even for the owner.
- **Foreign keys between firm-owned tables include `firm_id`** (for example
  `(firm_id, client_id) references client (firm_id, id)`). Foreign key checks bypass row-level
  security, so a single-column key would let one firm's row point at another firm's.
- **Restricted files return 404, not 403**, and anything that lists clients (households, related
  parties, the audit log) leaves restricted files out rather than masking them. Audit events carry
  `client_ids`, the clients they are about, so the audit search can filter them.
- **Users and firms are under RLS too.** The one cross-firm read is `auth_find_user(email)`, a
  `SECURITY DEFINER` function used by sign-in. It returns only the id, firm, password hash and
  active flag.
- **No hard deletes of clients.** Records are kept for the firm's retention period. After that,
  `ClientService.erase` anonymises the client and calls `erase_client_records()`. That database
  function refuses unless the client is inactive, not on legal hold and past retention. It is the
  only path past the append-only audit and fact-find triggers: they allow a change only when a
  transaction-local flag is set and the statement runs as the table owner.
- **Personal numbers stay out of URLs.** The web app searches with `POST /api/clients/search`, so
  an ID number typed into search never reaches the address bar or access logs.

## Not built yet

Next steps in roadmap order (phase 1):

1. **May 2027 (rest):** document storage (encrypted, versioned), tasks and notes. Fact find
   follow-ups: joint fact finds for couples, and a side-by-side comparison of two versions.
2. **June:** meeting capture with AI-drafted notes. Every AI change needs adviser approval.
3. **July to August:** risk profiling, needs analysis, record of advice, e-signature.
4. **September:** Xplan migration tool.

Before any real client data is loaded:

- Multi-factor authentication and lockout after repeated failed sign-ins.
- Move the access token from `sessionStorage` to an HttpOnly cookie, or add a refresh-token flow.
- Secrets from a vault rather than environment variables; rotate the JWT key.
- POPIA: consent and purpose records, and data subject requests. Confirm the retention period
  with a lawyer. Erasure does not yet reach documents, search indexes or backups, because those
  do not exist yet; it must when they do.
- Hosting in a South African cloud region, backups and a tested restore.
- An independent penetration test (Gate 1 requirement).
