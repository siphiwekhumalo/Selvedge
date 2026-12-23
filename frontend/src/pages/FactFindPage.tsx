import { useEffect, useState, type ReactNode } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError } from '../lib/api';
import { useAuth } from '../lib/auth';
import { formatDate, formatDateTime } from '../lib/format';
import {
  assetLabels,
  coverLabels,
  dependantLabels,
  employmentLabels,
  expenseLabels,
  goalLabels,
  incomeLabels,
  liabilityLabels,
  newId,
  priorityLabels,
  type Asset,
  type Cover,
  type Dependant,
  type Expense,
  type FactFindData,
  type FactFindDraft,
  type FactFindVersion,
  type Goal,
  type Income,
  type Liability,
} from '../lib/factFind';
import type { ClientDetail } from '../lib/types';
import { useLoad } from '../lib/useLoad';
import { ListEditor } from '../components/ListEditor';
import { FactFindSummary } from '../components/FactFindSummary';
import { Empty, ErrorAlert, Field, Loading, Modal } from '../components/ui';

const sections = [
  ['employment', 'Employment and health'],
  ['dependants', 'Dependants'],
  ['income', 'Income'],
  ['expenses', 'Expenses'],
  ['assets', 'Assets'],
  ['liabilities', 'Liabilities'],
  ['cover', 'Cover'],
  ['goals', 'Goals'],
  ['estate', 'Estate'],
  ['notes', "Client's own words"],
] as const;

export function FactFindPage() {
  const { id: clientId } = useParams<{ id: string }>();
  const { can } = useAuth();
  const { data: client } = useLoad(() => api.get<ClientDetail>(`/clients/${clientId}`), [clientId]);
  const { data: loaded, error: loadError, loading, setData: setLoaded } = useLoad(
    () => api.get<FactFindDraft | undefined>(`/clients/${clientId}/fact-find`),
    [clientId],
  );

  const [data, setData] = useState<FactFindData | null>(null);
  const [dirty, setDirty] = useState(false);
  const [viewing, setViewing] = useState<number | 'draft'>('draft');
  const [version, setVersion] = useState<FactFindVersion | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const [completing, setCompleting] = useState(false);

  useEffect(() => {
    if (loaded) {
      setData(loaded.data);
      setDirty(false);
    }
  }, [loaded]);

  useEffect(() => {
    if (!dirty) return;
    const warn = (e: BeforeUnloadEvent) => e.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  useEffect(() => {
    if (viewing === 'draft') {
      setVersion(null);
      return;
    }
    api
      .get<FactFindVersion>(`/clients/${clientId}/fact-find/versions/${viewing}`)
      .then(setVersion)
      .catch((e) => setError(e instanceof ApiError ? e : new ApiError(0, String(e))));
  }, [viewing, clientId]);

  const canEdit = can('CLIENT_WRITE');
  const canComplete = can('FACT_FIND_COMPLETE');

  function change<K extends keyof FactFindData>(key: K, value: FactFindData[K]) {
    setData((d) => (d ? { ...d, [key]: value } : d));
    setDirty(true);
  }

  async function run<T>(action: () => Promise<T>): Promise<T | undefined> {
    setBusy(true);
    setError(null);
    try {
      return await action();
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
      return undefined;
    } finally {
      setBusy(false);
    }
  }

  async function start() {
    const draft = await run(() => api.post<FactFindDraft>(`/clients/${clientId}/fact-find`));
    if (draft) setLoaded(draft);
  }

  async function save(): Promise<FactFindDraft | undefined> {
    if (!loaded || !data) return undefined;
    const saved = await run(() =>
      api.put<FactFindDraft>(`/clients/${clientId}/fact-find`, { data, lockVersion: loaded.lockVersion }),
    );
    if (saved) setLoaded(saved);
    return saved;
  }

  async function complete(note: string) {
    let current = loaded;
    if (dirty) current = await save();
    if (!current) return;
    const done = await run(() =>
      api.post<FactFindDraft>(`/clients/${clientId}/fact-find/complete`, { note, lockVersion: current!.lockVersion }),
    );
    if (done) {
      setLoaded(done);
      setCompleting(false);
    }
  }

  const crumbs = (
    <div className="crumbs">
      <Link to="/clients">Clients</Link> / <Link to={`/clients/${clientId}`}>{client?.displayName ?? '…'}</Link> / Fact find
    </div>
  );

  if (loading && loaded === undefined) return <Loading />;
  if (loadError)
    return (
      <div className="page">
        {crumbs}
        <ErrorAlert error={loadError} />
      </div>
    );

  if (!loaded || !data)
    return (
      <div className="page">
        {crumbs}
        <div className="card">
          <Empty title="No fact find yet">
            <p style={{ margin: '0 0 12px' }}>
              Capture the client's circumstances, finances and goals. Dependants are copied from the client's household.
            </p>
            <ErrorAlert error={error} />
            {canEdit && (
              <button className="btn btn-primary" onClick={start} disabled={busy}>
                Start fact find
              </button>
            )}
          </Empty>
        </div>
      </div>
    );

  const readOnly = !canEdit || viewing !== 'draft';
  const shown = viewing === 'draft' ? data : version?.data;
  const summary = viewing === 'draft' ? loaded.summary : version?.summary;
  const latest = loaded.versions[0];

  return (
    <div className="page ff-page">
      {crumbs}
      <div className="page-head">
        <div>
          <h1>Fact find</h1>
          <div className="sub">
            {viewing !== 'draft' && version ? (
              <>
                Version {version.versionNo}, completed {formatDateTime(version.completedAt)} by {version.completedByName}. Read only.
              </>
            ) : latest ? (
              <>
                Version {latest.versionNo} completed {formatDate(latest.completedAt)} by {latest.completedByName}.{' '}
                {loaded.changedSinceVersion || dirty ? <span className="badge badge-amber">Draft has changes</span> : <span className="badge badge-green">Up to date</span>}
              </>
            ) : (
              <>
                Draft, not yet completed. Last saved {formatDateTime(loaded.updatedAt)}
                {loaded.updatedByName ? ` by ${loaded.updatedByName}` : ''}.
              </>
            )}
          </div>
        </div>
        <div className="row">
          {loaded.versions.length > 0 && (
            <select
              aria-label="Show version"
              value={String(viewing)}
              onChange={(e) => setViewing(e.target.value === 'draft' ? 'draft' : Number(e.target.value))}
              style={{ width: 'auto' }}
            >
              <option value="draft">Current draft</option>
              {loaded.versions.map((v) => (
                <option key={v.versionNo} value={v.versionNo}>
                  Version {v.versionNo} · {formatDate(v.completedAt)}
                </option>
              ))}
            </select>
          )}
          {viewing === 'draft' && canEdit && (
            <button className="btn" onClick={save} disabled={busy || !dirty}>
              {busy ? 'Saving…' : dirty ? 'Save draft' : 'Saved'}
            </button>
          )}
          {viewing === 'draft' && canComplete && (
            <button
              className="btn btn-primary"
              onClick={() => setCompleting(true)}
              disabled={busy || (!dirty && !loaded.changedSinceVersion)}
              title={!dirty && !loaded.changedSinceVersion ? 'Nothing has changed since the last version' : undefined}
            >
              Complete version {loaded.latestVersionNo + 1}
            </button>
          )}
        </div>
      </div>

      {error && (
        <div style={{ marginBottom: 16 }}>
          <ErrorAlert error={error} />
          {error.status === 409 && (
            <button className="btn btn-sm" style={{ marginTop: 8 }} onClick={() => window.location.reload()}>
              Reload the latest version
            </button>
          )}
        </div>
      )}

      <nav className="ff-nav" aria-label="Sections">
        {sections.map(([id, label]) => (
          <a key={id} href={`#ff-${id}`}>
            {label}
          </a>
        ))}
      </nav>

      {!shown || !summary ? (
        <Loading />
      ) : (
        <div className="ff-layout">
          <div className="stack">
            <Sections data={shown} readOnly={readOnly} change={change} />
          </div>
          <aside className="ff-aside">
            <FactFindSummary summary={summary} stale={viewing === 'draft' && dirty} />
          </aside>
        </div>
      )}

      {completing && (
        <CompleteDialog
          versionNo={loaded.latestVersionNo + 1}
          missing={dirty ? [] : loaded.summary.missing}
          dirty={dirty}
          busy={busy}
          error={error}
          onClose={() => setCompleting(false)}
          onComplete={complete}
        />
      )}
    </div>
  );
}

function Section({ id, title, hint, children }: { id: string; title: string; hint?: string; children: ReactNode }) {
  return (
    <section className="card" id={`ff-${id}`}>
      <div className="card-head">
        <div>
          <h2>{title}</h2>
          {hint && <div className="muted small">{hint}</div>}
        </div>
      </div>
      <div className="card-pad">{children}</div>
    </section>
  );
}

function Sections({
  data,
  readOnly,
  change,
}: {
  data: FactFindData;
  readOnly: boolean;
  change: <K extends keyof FactFindData>(key: K, value: FactFindData[K]) => void;
}) {
  const emp = data.employment ?? {};
  const estate = data.estate ?? {};
  const setEmp = (patch: Partial<typeof emp>) => change('employment', { ...emp, ...patch });
  const setEstate = (patch: Partial<typeof estate>) => change('estate', { ...estate, ...patch });
  const yesNo = (v?: boolean | null) => (v === true ? 'yes' : v === false ? 'no' : '');
  const fromYesNo = (s: string) => (s === 'yes' ? true : s === 'no' ? false : null);

  return (
    <>
      <Section id="employment" title="Employment and health">
        <div className="grid-3">
          <Field label="Employment status" htmlFor="ff-status">
            <select id="ff-status" disabled={readOnly} value={emp.status ?? ''} onChange={(e) => setEmp({ status: (e.target.value || null) as typeof emp.status })}>
              <option value="">Not recorded</option>
              {Object.entries(employmentLabels).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Occupation" htmlFor="ff-occ">
            <input id="ff-occ" disabled={readOnly} value={emp.occupation ?? ''} onChange={(e) => setEmp({ occupation: e.target.value || null })} />
          </Field>
          <Field label="Employer or business" htmlFor="ff-employer">
            <input id="ff-employer" disabled={readOnly} value={emp.employer ?? ''} onChange={(e) => setEmp({ employer: e.target.value || null })} />
          </Field>
          <Field label="Planned retirement age" htmlFor="ff-ret">
            <input
              id="ff-ret"
              type="number"
              min={40}
              max={80}
              disabled={readOnly}
              value={emp.plannedRetirementAge ?? ''}
              onChange={(e) => setEmp({ plannedRetirementAge: e.target.value ? Number(e.target.value) : null })}
            />
          </Field>
          <Field label="Smoker" htmlFor="ff-smoker">
            <select id="ff-smoker" disabled={readOnly} value={yesNo(emp.smoker)} onChange={(e) => setEmp({ smoker: fromYesNo(e.target.value) })}>
              <option value="">Not recorded</option>
              <option value="no">No</option>
              <option value="yes">Yes</option>
            </select>
          </Field>
        </div>
        <div style={{ marginTop: 14 }}>
          <Field label="Health notes" htmlFor="ff-health" hint="Conditions that may affect cover or life expectancy.">
            <textarea id="ff-health" rows={2} disabled={readOnly} value={emp.healthNotes ?? ''} onChange={(e) => setEmp({ healthNotes: e.target.value || null })} />
          </Field>
        </div>
      </Section>

      <Section id="dependants" title="Dependants" hint="People the client supports financially.">
        <ListEditor<Dependant>
          rows={data.dependants}
          onChange={(rows) => change('dependants', rows)}
          readOnly={readOnly}
          addLabel="Add dependant"
          emptyText="No dependants recorded."
          newRow={() => ({ id: newId(), relationship: 'CHILD' })}
          columns={[
            { key: 'name', label: 'Name', kind: 'text' },
            { key: 'relationship', label: 'Relationship', kind: 'select', options: dependantLabels, width: 140 },
            { key: 'dateOfBirth', label: 'Date of birth', kind: 'date', width: 160 },
            { key: 'supportUntilAge', label: 'Support until age', kind: 'number', width: 130 },
          ]}
        />
      </Section>

      <Section id="income" title="Income" hint="Monthly amounts. Average irregular income such as bonuses over 12 months.">
        <ListEditor<Income>
          rows={data.income}
          onChange={(rows) => change('income', rows)}
          readOnly={readOnly}
          addLabel="Add income"
          emptyText="No income recorded."
          newRow={() => ({ id: newId(), type: 'SALARY' })}
          columns={[
            { key: 'type', label: 'Type', kind: 'select', options: incomeLabels, width: 200 },
            { key: 'description', label: 'Description', kind: 'text' },
            { key: 'grossMonthly', label: 'Gross / month', kind: 'money', width: 150 },
            { key: 'netMonthly', label: 'Net / month', kind: 'money', width: 150 },
          ]}
        />
      </Section>

      <Section
        id="expenses"
        title="Living expenses"
        hint="Monthly. Leave out debt repayments, insurance premiums and savings: they are captured in their own sections."
      >
        <ListEditor<Expense>
          rows={data.expenses}
          onChange={(rows) => change('expenses', rows)}
          readOnly={readOnly}
          addLabel="Add expense"
          emptyText="No expenses recorded."
          newRow={() => ({ id: newId(), category: 'HOUSING' })}
          columns={[
            { key: 'category', label: 'Category', kind: 'select', options: expenseLabels, width: 240 },
            { key: 'description', label: 'Description', kind: 'text' },
            { key: 'monthly', label: 'Per month', kind: 'money', width: 150 },
          ]}
        />
      </Section>

      <Section id="assets" title="Assets" hint="Today's values. Include monthly contributions to investments and retirement funds.">
        <ListEditor<Asset>
          rows={data.assets}
          onChange={(rows) => change('assets', rows)}
          readOnly={readOnly}
          addLabel="Add asset"
          emptyText="No assets recorded."
          newRow={() => ({ id: newId(), type: 'CASH' })}
          columns={[
            { key: 'type', label: 'Type', kind: 'select', options: assetLabels, width: 190 },
            { key: 'description', label: 'Description', kind: 'text' },
            { key: 'provider', label: 'Provider', kind: 'text', width: 140 },
            { key: 'value', label: 'Value', kind: 'money', width: 150 },
            { key: 'monthlyContribution', label: 'Contribution / month', kind: 'money', width: 150 },
          ]}
        />
      </Section>

      <Section id="liabilities" title="Liabilities">
        <ListEditor<Liability>
          rows={data.liabilities}
          onChange={(rows) => change('liabilities', rows)}
          readOnly={readOnly}
          addLabel="Add liability"
          emptyText="No debt recorded."
          newRow={() => ({ id: newId(), type: 'HOME_LOAN' })}
          columns={[
            { key: 'type', label: 'Type', kind: 'select', options: liabilityLabels, width: 170 },
            { key: 'lender', label: 'Lender', kind: 'text' },
            { key: 'balance', label: 'Balance', kind: 'money', width: 150 },
            { key: 'monthlyRepayment', label: 'Repayment / month', kind: 'money', width: 150 },
            { key: 'interestRate', label: 'Rate %', kind: 'percent', width: 90 },
          ]}
        />
      </Section>

      <Section id="cover" title="Cover" hint="Existing policies. For income protection, enter the monthly benefit.">
        <ListEditor<Cover>
          rows={data.cover}
          onChange={(rows) => change('cover', rows)}
          readOnly={readOnly}
          addLabel="Add policy"
          emptyText="No policies recorded."
          newRow={() => ({ id: newId(), type: 'LIFE' })}
          columns={[
            { key: 'type', label: 'Type', kind: 'select', options: coverLabels, width: 200 },
            { key: 'provider', label: 'Provider', kind: 'text' },
            { key: 'policyNumber', label: 'Policy number', kind: 'text', width: 140 },
            { key: 'coverAmount', label: 'Cover', kind: 'money', width: 150 },
            { key: 'monthlyPremium', label: 'Premium / month', kind: 'money', width: 140 },
          ]}
        />
      </Section>

      <Section id="goals" title="Goals" hint="What the client wants to achieve, in order of importance.">
        <ListEditor<Goal>
          rows={data.goals}
          onChange={(rows) => change('goals', rows)}
          readOnly={readOnly}
          addLabel="Add goal"
          emptyText="No goals recorded."
          newRow={() => ({ id: newId(), type: 'RETIREMENT', priority: 'HIGH' })}
          columns={[
            { key: 'type', label: 'Goal', kind: 'select', options: goalLabels, width: 160 },
            { key: 'description', label: 'Description', kind: 'text' },
            { key: 'targetAmount', label: 'Target amount', kind: 'money', width: 150 },
            { key: 'targetDate', label: 'By', kind: 'date', width: 160 },
            { key: 'priority', label: 'Priority', kind: 'select', options: priorityLabels, width: 110 },
          ]}
        />
      </Section>

      <Section id="estate" title="Estate">
        <div className="grid-3">
          <Field label="Has a valid will" htmlFor="ff-will">
            <select id="ff-will" disabled={readOnly} value={yesNo(estate.hasWill)} onChange={(e) => setEstate({ hasWill: fromYesNo(e.target.value) })}>
              <option value="">Not recorded</option>
              <option value="yes">Yes</option>
              <option value="no">No</option>
            </select>
          </Field>
          <Field label="Last updated" htmlFor="ff-willdate">
            <input id="ff-willdate" type="date" disabled={readOnly || estate.hasWill !== true} value={estate.willLastUpdated ?? ''} onChange={(e) => setEstate({ willLastUpdated: e.target.value || null })} />
          </Field>
          <Field label="Original held by" htmlFor="ff-heldby">
            <input id="ff-heldby" disabled={readOnly || estate.hasWill !== true} value={estate.willHeldBy ?? ''} onChange={(e) => setEstate({ willHeldBy: e.target.value || null })} />
          </Field>
          <Field label="Executor" htmlFor="ff-exec">
            <input id="ff-exec" disabled={readOnly} value={estate.executor ?? ''} onChange={(e) => setEstate({ executor: e.target.value || null })} />
          </Field>
        </div>
        <div style={{ marginTop: 14 }}>
          <Field label="Estate notes" htmlFor="ff-estnotes">
            <textarea id="ff-estnotes" rows={2} disabled={readOnly} value={estate.notes ?? ''} onChange={(e) => setEstate({ notes: e.target.value || null })} />
          </Field>
        </div>
      </Section>

      <Section id="notes" title="Client's own words" hint="Needs, worries and priorities as the client expressed them.">
        <textarea
          aria-label="Client's own words"
          rows={5}
          disabled={readOnly}
          value={data.clientNotes ?? ''}
          onChange={(e) => change('clientNotes', e.target.value || null)}
        />
      </Section>
    </>
  );
}

function CompleteDialog({
  versionNo,
  missing,
  dirty,
  busy,
  error,
  onClose,
  onComplete,
}: {
  versionNo: number;
  missing: string[];
  dirty: boolean;
  busy: boolean;
  error: ApiError | null;
  onClose: () => void;
  onComplete: (note: string) => void;
}) {
  const [note, setNote] = useState('');
  return (
    <Modal title={`Complete version ${versionNo}`} onClose={onClose}>
      <div className="modal-body">
        <p style={{ margin: 0 }}>
          Completing freezes the fact find as version {versionNo}. It cannot be changed afterwards; later edits go into a new draft.
          {dirty && ' Your unsaved changes will be saved first.'}
        </p>
        {missing.length > 0 && (
          <div className="alert alert-warn">
            Capture these first: <strong>{missing.join('; ')}</strong>.
          </div>
        )}
        <ErrorAlert error={error} />
        <Field label="Note (optional)" htmlFor="ff-note" hint="For example: Captured at review meeting on 3 May.">
          <textarea id="ff-note" rows={2} value={note} onChange={(e) => setNote(e.target.value)} maxLength={1000} />
        </Field>
      </div>
      <div className="form-actions">
        <button className="btn" onClick={onClose}>
          Cancel
        </button>
        <button className="btn btn-primary" disabled={busy || missing.length > 0} onClick={() => onComplete(note)}>
          {busy ? 'Completing…' : `Complete version ${versionNo}`}
        </button>
      </div>
    </Modal>
  );
}
