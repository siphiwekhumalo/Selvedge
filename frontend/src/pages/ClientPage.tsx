import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api, ApiError } from '../lib/api';
import { useAuth } from '../lib/auth';
import { countryName } from '../lib/countries';
import {
  actionLabel,
  ageFrom,
  formatDate,
  formatDateTime,
  idTypeLabels,
  kindLabels,
  maritalLabels,
  relationshipLabels,
  trustTypeLabels,
} from '../lib/format';
import type { AuditEvent, ClientDetail, Household, Page, User } from '../lib/types';
import { useLoad } from '../lib/useLoad';
import { ClientForm } from '../components/ClientForm';
import { HouseholdEditor } from '../components/HouseholdEditor';
import { AuditChanges } from '../components/AuditChanges';
import { FactFindSummary } from '../components/FactFindSummary';
import { RelatedParties } from '../components/RelatedParties';
import { RetentionPanel } from '../components/RetentionPanel';
import type { FactFindDraft } from '../lib/factFind';
import { Avatar, Empty, ErrorAlert, Loading, RestrictedBadge, StatusBadge } from '../components/ui';

type Tab = 'details' | 'factfind' | 'household' | 'parties' | 'access' | 'retention' | 'history';

const tabLabels: Record<Tab, string> = {
  details: 'Details',
  factfind: 'Fact find',
  household: 'Household',
  parties: 'Related parties',
  access: 'Access',
  retention: 'Retention',
  history: 'History',
};

export function ClientPage() {
  const { id } = useParams<{ id: string }>();
  const { user, can } = useAuth();
  const navigate = useNavigate();
  const [tab, setTab] = useState<Tab>('details');
  const [editing, setEditing] = useState(false);
  const { data: client, error, loading, setData } = useLoad(() => api.get<ClientDetail>(`/clients/${id}`), [id]);

  useEffect(() => {
    setTab('details');
    setEditing(false);
  }, [id]);

  if (loading && !client) return <Loading />;
  if (error?.status === 404)
    return (
      <div className="page">
        <Empty title="Client not found">
          This file does not exist or is restricted. <Link to="/clients">Back to clients</Link>
        </Empty>
      </div>
    );
  if (error || !client)
    return (
      <div className="page">
        <ErrorAlert error={error} />
      </div>
    );

  const individual = client.kind === 'INDIVIDUAL';
  const erased = !!client.retention.erasedAt;
  const canManageAccess =
    !erased && can('CLIENT_RESTRICT') && (user?.role !== 'ADVISER' || client.adviserId === user?.id);
  const canSeeRetention = can('RETENTION_MANAGE') || can('CLIENT_ERASE');
  const age = individual ? ageFrom(client.dateOfBirth) : null;

  const tabs: Tab[] = erased
    ? ['details', ...(canSeeRetention ? (['retention'] as Tab[]) : []), 'history']
    : [
        'details',
        ...((individual ? ['factfind', 'household'] : []) as Tab[]),
        'parties',
        ...((canManageAccess ? ['access'] : []) as Tab[]),
        ...((canSeeRetention ? ['retention'] : []) as Tab[]),
        'history',
      ];

  return (
    <div className="page">
      <div className="crumbs">
        <Link to="/clients">Clients</Link> / {client.displayName}
      </div>
      <div className="page-head">
        <div className="row" style={{ gap: 14, flexWrap: 'nowrap' }}>
          <Avatar name={client.displayName} large />
          <div>
            <div className="row" style={{ gap: 8 }}>
              <h1>
                {individual && client.title ? `${client.title} ` : ''}
                {client.displayName}
              </h1>
              {!individual && <span className="badge badge-indigo">{kindLabels[client.kind]}</span>}
              <StatusBadge status={client.status} />
              {client.restricted && <RestrictedBadge />}
              {client.retention.legalHold && <span className="badge badge-amber">Legal hold</span>}
              {erased && <span className="badge badge-red">Erased</span>}
            </div>
            <div className="sub">
              {[
                individual && client.preferredName && `Known as ${client.preferredName}`,
                !individual && client.tradingName && `Trading as ${client.tradingName}`,
                age !== null && `${age} years old`,
                client.adviserName ? `Adviser: ${client.adviserName}` : 'No adviser assigned',
              ]
                .filter(Boolean)
                .join(' · ')}
            </div>
          </div>
        </div>
        {can('CLIENT_WRITE') && !erased && tab === 'details' && !editing && (
          <button className="btn" onClick={() => setEditing(true)}>
            Edit details
          </button>
        )}
      </div>

      <div className="tabs" role="tablist">
        {tabs.map((t) => (
          <button key={t} role="tab" aria-selected={tab === t} onClick={() => setTab(t)}>
            {t === 'parties' && individual ? 'Trusts and companies' : tabLabels[t]}
          </button>
        ))}
      </div>

      {tab === 'details' &&
        (editing ? (
          <ClientForm
            client={client}
            onCancel={() => setEditing(false)}
            onSaved={(c) => {
              setData(c);
              setEditing(false);
            }}
          />
        ) : erased ? (
          <div className="card card-pad">
            <Empty title="Personal information erased">
              This former client's details were erased on {formatDateTime(client.retention.erasedAt)} after the
              retention period ended.
            </Empty>
          </div>
        ) : (
          <DetailsView client={client} />
        ))}
      {tab === 'factfind' && <FactFindTab clientId={client.id} />}
      {tab === 'household' && <HouseholdTab client={client} onOpen={(cid) => navigate(`/clients/${cid}`)} />}
      {tab === 'parties' && <RelatedParties client={client} />}
      {tab === 'access' && canManageAccess && <AccessTab client={client} onSaved={setData} />}
      {tab === 'retention' && <RetentionPanel client={client} onChanged={setData} />}
      {tab === 'history' && <HistoryTab clientId={client.id} />}
    </div>
  );
}

function DetailsView({ client }: { client: ClientDetail }) {
  const v = (s?: string | null) => s || <span className="muted">—</span>;
  const individual = client.kind === 'INDIVIDUAL';
  return (
    <div className="grid-2">
      <div className="card card-pad">
        <h2 style={{ marginBottom: 14 }}>{individual ? 'Identity' : kindLabels[client.kind]}</h2>
        {individual ? (
          <dl className="dl">
            <dt>Full name</dt>
            <dd>{[client.title, client.firstName, client.middleNames, client.lastName].filter(Boolean).join(' ')}</dd>
            <dt>{client.idType ? idTypeLabels[client.idType] : 'ID number'}</dt>
            <dd className="mono">
              {v(client.idNumber)}
              {client.idType === 'PASSPORT' && client.passportCountry && (
                <span className="muted small"> ({countryName(client.passportCountry)})</span>
              )}
            </dd>
            <dt>Date of birth</dt>
            <dd>{formatDate(client.dateOfBirth)}</dd>
            <dt>Nationality</dt>
            <dd>{client.nationality ? countryName(client.nationality) : v(null)}</dd>
            <dt>Income tax number</dt>
            <dd className="mono">{v(client.taxNumber)}</dd>
            <dt>Marital status</dt>
            <dd>{client.maritalStatus ? maritalLabels[client.maritalStatus] : v(null)}</dd>
          </dl>
        ) : (
          <dl className="dl">
            <dt>Registered name</dt>
            <dd>{client.legalName}</dd>
            <dt>Trading name</dt>
            <dd>{v(client.tradingName)}</dd>
            {client.kind === 'TRUST' && (
              <>
                <dt>Trust type</dt>
                <dd>{client.trustType ? trustTypeLabels[client.trustType] : v(null)}</dd>
              </>
            )}
            <dt>{client.kind === 'TRUST' ? "Master's reference" : 'Registration number'}</dt>
            <dd className="mono">{v(client.registrationNumber)}</dd>
            <dt>Registered in</dt>
            <dd>{countryName(client.registrationCountry)}</dd>
            <dt>Income tax number</dt>
            <dd className="mono">{v(client.taxNumber)}</dd>
          </dl>
        )}
      </div>
      <div className="stack">
        <div className="card card-pad">
          <h2 style={{ marginBottom: 14 }}>Contact</h2>
          <dl className="dl">
            <dt>Email</dt>
            <dd>{client.email ? <a href={`mailto:${client.email}`}>{client.email}</a> : v(null)}</dd>
            <dt>Mobile</dt>
            <dd>{client.mobile ? <a href={`tel:${client.mobile}`}>{client.mobile}</a> : v(null)}</dd>
          </dl>
        </div>
        <div className="card card-pad">
          <h2 style={{ marginBottom: 14 }}>Record</h2>
          <dl className="dl">
            <dt>Created</dt>
            <dd>{formatDateTime(client.createdAt)}</dd>
            <dt>Last changed</dt>
            <dd>{formatDateTime(client.updatedAt)}</dd>
          </dl>
        </div>
      </div>
    </div>
  );
}

function HouseholdTab({ client, onOpen }: { client: ClientDetail; onOpen: (clientId: string) => void }) {
  const { can } = useAuth();
  const [editing, setEditing] = useState(false);
  const { data: household, error, loading, setData } = useLoad(
    () => api.get<Household | undefined>(`/households/by-client/${client.id}`),
    [client.id],
  );
  if (loading && household === undefined) return <Loading />;
  return (
    <div className="card">
      <ErrorAlert error={error} />
      {household ? (
        <>
          <div className="card-head">
            <h2>{household.name}</h2>
            {can('HOUSEHOLD_WRITE') && (
              <button className="btn btn-sm" onClick={() => setEditing(true)}>
                Edit household
              </button>
            )}
          </div>
          <table className="table">
            <tbody>
              {household.members.map((m) => (
                <tr
                  key={m.clientId}
                  className={m.clientId !== client.id ? 'clickable' : undefined}
                  onClick={() => m.clientId !== client.id && onOpen(m.clientId)}
                >
                  <td style={{ width: 48 }}>
                    <Avatar name={m.displayName} />
                  </td>
                  <td>
                    {m.displayName}
                    {m.clientId === client.id && <span className="muted small"> (this client)</span>}
                  </td>
                  <td>
                    <span className="badge">{relationshipLabels[m.relationship]}</span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      ) : (
        <Empty title="Not in a household">
          <p style={{ margin: '0 0 12px' }}>Group spouses and dependants so they can be advised together.</p>
          {can('HOUSEHOLD_WRITE') && (
            <button className="btn btn-primary" onClick={() => setEditing(true)}>
              Create household
            </button>
          )}
        </Empty>
      )}
      {editing && (
        <HouseholdEditor
          household={household ?? undefined}
          seed={household ? undefined : { clientId: client.id, displayName: client.displayName }}
          onClose={() => setEditing(false)}
          onSaved={(h) => {
            setEditing(false);
            setData(h.members.some((m) => m.clientId === client.id) ? h : undefined);
          }}
        />
      )}
    </div>
  );
}

function AccessTab({ client, onSaved }: { client: ClientDetail; onSaved: (c: ClientDetail) => void }) {
  const { user } = useAuth();
  const { data: users } = useLoad(() => api.get<User[]>('/users'), []);
  const [restricted, setRestricted] = useState(client.restricted);
  const [selected, setSelected] = useState<Set<string>>(() => new Set(client.access.map((a) => a.userId)));
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const [saved, setSaved] = useState(false);

  // People who always have access to a restricted file and so need no grant.
  const alwaysAllowed = (u: User) => u.id === client.adviserId || u.role === 'COMPLIANCE';
  const candidates = (users ?? []).filter((u) => u.active && !alwaysAllowed(u));

  async function save() {
    setBusy(true);
    setError(null);
    setSaved(false);
    try {
      const updated = await api.put<ClientDetail>(`/clients/${client.id}/access`, {
        restricted,
        userIds: restricted ? [...selected] : [],
      });
      onSaved(updated);
      setSelected(new Set(updated.access.map((a) => a.userId)));
      setSaved(true);
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card">
      <div className="card-pad stack">
        <ErrorAlert error={error} />
        {saved && <div className="alert alert-info">Access saved. The change is recorded in the client's history.</div>}
        <label className="checkbox" style={{ fontWeight: 600 }}>
          <input type="checkbox" checked={restricted} onChange={(e) => setRestricted(e.target.checked)} />
          Restrict this client file
        </label>
        <p className="muted" style={{ margin: 0 }}>
          Use this for staff members' own files, high-profile clients, or anyone who asked for extra privacy. A restricted
          file is left out of search, households, related parties and the audit log for colleagues who are not listed here.
          The client's adviser{client.adviserName ? ` (${client.adviserName})` : ''} and compliance officers can always
          open it.
        </p>
        {restricted && (
          <div className="field">
            <label>Also allow</label>
            {candidates.length === 0 && <span className="muted">No other active colleagues.</span>}
            {candidates.map((u) => (
              <label key={u.id} className="checkbox">
                <input
                  type="checkbox"
                  checked={selected.has(u.id)}
                  onChange={(e) =>
                    setSelected((s) => {
                      const next = new Set(s);
                      if (e.target.checked) next.add(u.id);
                      else next.delete(u.id);
                      return next;
                    })
                  }
                />
                {u.fullName} <span className="muted small">{u.roleLabel}</span>
                {u.id === user?.id && <span className="muted small">(you)</span>}
              </label>
            ))}
          </div>
        )}
      </div>
      <div className="form-actions">
        <button className="btn btn-primary" onClick={save} disabled={busy}>
          {busy ? 'Saving…' : 'Save access'}
        </button>
      </div>
    </div>
  );
}

function HistoryTab({ clientId }: { clientId: string }) {
  const { data, error, loading } = useLoad(
    () => api.get<Page<AuditEvent>>(`/clients/${clientId}/history?size=100`),
    [clientId],
  );
  if (loading && !data) return <Loading />;
  return (
    <div className="card">
      <ErrorAlert error={error} />
      {data && data.items.length === 0 && <Empty title="No history yet" />}
      {data && data.items.length > 0 && (
        <ul className="timeline">
          {data.items.map((e) => (
            <li key={e.id}>
              <div className="muted small">{formatDateTime(e.occurredAt)}</div>
              <div>
                <div>
                  <strong>{actionLabel(e.action)}</strong> <span className="muted">by {e.actorName ?? 'System'}</span>
                </div>
                {e.action !== 'CLIENT_VIEWED' && <div className="muted small">{e.summary}</div>}
                <AuditChanges changes={e.changes} />
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function FactFindTab({ clientId }: { clientId: string }) {
  const { data: ff, error, loading } = useLoad(
    () => api.get<FactFindDraft | undefined>(`/clients/${clientId}/fact-find`),
    [clientId],
  );
  if (loading && ff === undefined) return <Loading />;
  if (error) return <ErrorAlert error={error} />;
  if (!ff)
    return (
      <div className="card">
        <Empty title="No fact find yet">
          <p style={{ margin: '0 0 12px' }}>Capture the client's circumstances, finances and goals before giving advice.</p>
          <Link className="btn btn-primary" to={`/clients/${clientId}/fact-find`}>
            Open fact find
          </Link>
        </Empty>
      </div>
    );
  const latest = ff.versions[0];
  return (
    <div className="ff-layout">
      <div className="card card-pad stack">
        <div className="row">
          <h2>Fact find</h2>
          {latest ? (
            ff.changedSinceVersion ? (
              <span className="badge badge-amber">Draft has changes since version {latest.versionNo}</span>
            ) : (
              <span className="badge badge-green">Version {latest.versionNo} is current</span>
            )
          ) : (
            <span className="badge">Draft, not yet completed</span>
          )}
          <span className="spacer" />
          <Link className="btn btn-primary" to={`/clients/${clientId}/fact-find`}>
            Open fact find
          </Link>
        </div>
        {ff.versions.length > 0 ? (
          <table className="table">
            <thead>
              <tr>
                <th>Version</th>
                <th>Completed</th>
                <th>By</th>
                <th>Note</th>
              </tr>
            </thead>
            <tbody>
              {ff.versions.map((v) => (
                <tr key={v.versionNo}>
                  <td>{v.versionNo}</td>
                  <td>{formatDateTime(v.completedAt)}</td>
                  <td>{v.completedByName}</td>
                  <td className="muted">{v.note ?? '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <p className="muted" style={{ margin: 0 }}>
            Last saved {formatDateTime(ff.updatedAt)}
            {ff.updatedByName ? ` by ${ff.updatedByName}` : ''}. An adviser completes it to create version 1.
          </p>
        )}
      </div>
      <FactFindSummary summary={ff.summary} />
    </div>
  );
}
