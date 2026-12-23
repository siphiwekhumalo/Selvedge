import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { api, query } from '../lib/api';
import { useAuth } from '../lib/auth';
import { ageFrom, formatDate, kindLabels } from '../lib/format';
import type { ClientKind, ClientStatus, ClientSummary, Page } from '../lib/types';
import { useDebounced, useLoad } from '../lib/useLoad';
import { Avatar, Empty, ErrorAlert, Loading, Pager, RestrictedBadge, SearchIcon, StatusBadge } from '../components/ui';

export function ClientListPage() {
  const { user, can } = useAuth();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  // The search text stays out of the address bar and the request URL: it may be an ID number.
  const [q, setQ] = useState('');
  const status = (params.get('status') ?? '') as ClientStatus | '';
  const kind = (params.get('kind') ?? '') as ClientKind | '';
  const mine = params.get('mine') === '1';
  const due = params.get('due') === '1';
  const canReviewRetention = can('RETENTION_MANAGE') || can('CLIENT_ERASE');
  const page = Number(params.get('page') ?? 0);
  const debounced = useDebounced(q);

  const { data, error, loading } = useLoad(
    () =>
      api.post<Page<ClientSummary>>(`/clients/search${query({ page })}`, {
        q: debounced || undefined,
        status: status || undefined,
        kind: kind || undefined,
        adviserId: mine ? user?.id : undefined,
        dueForErasure: due && canReviewRetention,
      }),
    [debounced, status, kind, mine, due, page],
  );

  function update(next: Record<string, string | null>) {
    const p = new URLSearchParams(params);
    for (const [k, v] of Object.entries(next)) {
      if (v === null || v === '') p.delete(k);
      else p.set(k, v);
    }
    if (!('page' in next)) p.delete('page');
    setParams(p, { replace: true });
  }

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Clients</h1>
          <div className="sub">Search by name, email, ID or registration number.</div>
        </div>
        {can('CLIENT_WRITE') && (
          <Link className="btn btn-primary" to="/clients/new">
            + New client
          </Link>
        )}
      </div>

      <div className="card">
        <div className="card-head">
          <div className="search">
            <SearchIcon />
            <input
              type="search"
              placeholder="Search clients"
              aria-label="Search clients"
              value={q}
              onChange={(e) => {
                setQ(e.target.value);
                update({});
              }}
            />
          </div>
          <div className="row">
            <select aria-label="Status" value={status} onChange={(e) => update({ status: e.target.value })} style={{ width: 150 }}>
              <option value="">All statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="PROSPECT">Prospect</option>
              <option value="INACTIVE">Inactive</option>
            </select>
            <select aria-label="Type" value={kind} onChange={(e) => update({ kind: e.target.value })} style={{ width: 150 }}>
              <option value="">All types</option>
              {Object.entries(kindLabels).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
            {canReviewRetention && (
              <label className="checkbox">
                <input type="checkbox" checked={due} onChange={(e) => update({ due: e.target.checked ? '1' : null })} />
                Due for erasure
              </label>
            )}
            {user?.role === 'ADVISER' || user?.role === 'PRACTICE_MANAGER' ? (
              <label className="checkbox">
                <input type="checkbox" checked={mine} onChange={(e) => update({ mine: e.target.checked ? '1' : null })} />
                My clients
              </label>
            ) : null}
          </div>
        </div>

        <ErrorAlert error={error} />
        {loading && !data ? (
          <Loading />
        ) : data && data.items.length === 0 ? (
          <Empty title={due ? 'Nothing due for erasure' : debounced || status || kind || mine ? 'No clients match' : 'No clients yet'}>
            {due
              ? 'No former client is past the retention period without a legal hold.'
              : debounced || status || kind || mine
                ? 'Try a different search or clear the filters.' : can('CLIENT_WRITE') ? 'Add your first client to get started.' : null}
          </Empty>
        ) : data ? (
          <>
            <table className="table">
              <thead>
                <tr>
                  <th>Client</th>
                  <th>Status</th>
                  <th>{due ? 'Relationship ended' : 'Age'}</th>
                  <th>Contact</th>
                  <th>Adviser</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((c) => (
                  <tr key={c.id} className="clickable" onClick={() => navigate(`/clients/${c.id}`)}>
                    <td>
                      <div className="row" style={{ flexWrap: 'nowrap' }}>
                        <Avatar name={c.displayName} />
                        <div>
                          <Link to={`/clients/${c.id}`} onClick={(e) => e.stopPropagation()} style={{ fontWeight: 600, color: 'var(--ink)' }}>
                            {c.kind === 'INDIVIDUAL' && c.lastName
                              ? `${c.lastName}, ${c.displayName.replace(` ${c.lastName}`, '')}`
                              : c.displayName}
                          </Link>
                          {c.kind !== 'INDIVIDUAL' && (
                            <span className="badge badge-indigo" style={{ marginLeft: 8 }}>
                              {kindLabels[c.kind]}
                            </span>
                          )}
                          {c.legalHold && (
                            <span className="badge badge-amber" style={{ marginLeft: 8 }}>
                              Legal hold
                            </span>
                          )}
                          {c.restricted && (
                            <span style={{ marginLeft: 8 }}>
                              <RestrictedBadge />
                            </span>
                          )}
                        </div>
                      </div>
                    </td>
                    <td>
                      <StatusBadge status={c.status} />
                    </td>
                    <td>
                      {due ? formatDate(c.relationshipEndedOn) : (ageFrom(c.dateOfBirth) ?? <span className="muted">—</span>)}
                    </td>
                    <td>
                      <div>{c.email ?? <span className="muted">—</span>}</div>
                      {c.mobile && <div className="muted small">{c.mobile}</div>}
                    </td>
                    <td>{c.adviserName ?? <span className="muted">Unassigned</span>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Pager
              page={data.page}
              totalPages={data.totalPages}
              totalItems={data.totalItems}
              noun="client"
              onPage={(p) => update({ page: String(p) })}
            />
          </>
        ) : null}
      </div>
    </div>
  );
}
