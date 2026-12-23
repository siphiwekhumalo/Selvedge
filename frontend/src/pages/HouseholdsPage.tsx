import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, ApiError, query } from '../lib/api';
import { useAuth } from '../lib/auth';
import { relationshipLabels } from '../lib/format';
import type { Household } from '../lib/types';
import { useDebounced, useLoad } from '../lib/useLoad';
import { HouseholdEditor } from '../components/HouseholdEditor';
import { Empty, ErrorAlert, Loading, LockIcon, SearchIcon } from '../components/ui';

export function HouseholdsPage() {
  const { can } = useAuth();
  const [q, setQ] = useState('');
  const debounced = useDebounced(q);
  const { data, error, loading, reload } = useLoad(() => api.get<Household[]>(`/households${query({ q: debounced })}`), [debounced]);
  const [editing, setEditing] = useState<Household | 'new' | null>(null);
  const [actionError, setActionError] = useState<ApiError | null>(null);

  async function dissolve(h: Household) {
    if (!window.confirm(`Dissolve "${h.name}"? The clients stay; only the grouping is removed.`)) return;
    setActionError(null);
    try {
      await api.delete(`/households/${h.id}`);
      reload();
    } catch (err) {
      setActionError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    }
  }

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Households</h1>
          <div className="sub">Clients who are advised together.</div>
        </div>
        {can('HOUSEHOLD_WRITE') && (
          <button className="btn btn-primary" onClick={() => setEditing('new')}>
            + New household
          </button>
        )}
      </div>
      <div className="card">
        <div className="card-head">
          <div className="search">
            <SearchIcon />
            <input type="search" placeholder="Search households or members" aria-label="Search households" value={q} onChange={(e) => setQ(e.target.value)} />
          </div>
        </div>
        <ErrorAlert error={error ?? actionError} />
        {loading && !data ? (
          <Loading />
        ) : data && data.length === 0 ? (
          <Empty title={debounced ? 'No households match' : 'No households yet'} />
        ) : data ? (
          <table className="table">
            <thead>
              <tr>
                <th>Household</th>
                <th>Members</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {data.map((h) => (
                <tr key={h.id}>
                  <td style={{ fontWeight: 600, width: '28%' }}>{h.name}</td>
                  <td>
                    <div className="row" style={{ gap: 6 }}>
                      {h.members.map((m) =>
                        m.visible ? (
                          <Link key={m.clientId} to={`/clients/${m.clientId}`} className="badge badge-indigo" title={relationshipLabels[m.relationship]}>
                            {m.displayName}
                            <span style={{ fontWeight: 400, opacity: 0.75 }}>· {relationshipLabels[m.relationship]}</span>
                          </Link>
                        ) : (
                          <span key={m.clientId} className="badge">
                            <LockIcon size={11} /> Restricted
                          </span>
                        ),
                      )}
                    </div>
                  </td>
                  <td className="num" style={{ whiteSpace: 'nowrap' }}>
                    {can('HOUSEHOLD_WRITE') && (
                      <>
                        <button className="btn btn-sm" onClick={() => setEditing(h)}>
                          Edit
                        </button>{' '}
                        <button className="btn btn-sm btn-danger" onClick={() => dissolve(h)}>
                          Dissolve
                        </button>
                      </>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : null}
      </div>
      {editing && (
        <HouseholdEditor
          household={editing === 'new' ? undefined : editing}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null);
            reload();
          }}
        />
      )}
    </div>
  );
}
