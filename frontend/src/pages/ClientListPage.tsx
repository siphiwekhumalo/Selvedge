import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { api, query } from '../lib/api';
import { useAuth } from '../lib/auth';
import { ageFrom } from '../lib/format';
import type { ClientStatus, ClientSummary, Page } from '../lib/types';
import { useDebounced, useLoad } from '../lib/useLoad';
import { Avatar, Empty, ErrorAlert, Loading, Pager, RestrictedBadge, SearchIcon, StatusBadge } from '../components/ui';

export function ClientListPage() {
  const { user, can } = useAuth();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const [q, setQ] = useState(params.get('q') ?? '');
  const status = (params.get('status') ?? '') as ClientStatus | '';
  const mine = params.get('mine') === '1';
  const page = Number(params.get('page') ?? 0);
  const debounced = useDebounced(q);

  const { data, error, loading } = useLoad(
    () =>
      api.get<Page<ClientSummary>>(
        `/clients${query({ q: debounced, status, adviserId: mine ? user?.id : undefined, page })}`,
      ),
    [debounced, status, mine, page],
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
          <div className="sub">Search by name, email or ID number.</div>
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
                update({ q: e.target.value });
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
          <Empty title={debounced || status || mine ? 'No clients match' : 'No clients yet'}>
            {debounced || status || mine ? 'Try a different search or clear the filters.' : can('CLIENT_WRITE') ? 'Add your first client to get started.' : null}
          </Empty>
        ) : data ? (
          <>
            <table className="table">
              <thead>
                <tr>
                  <th>Client</th>
                  <th>Status</th>
                  <th>Age</th>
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
                            {c.lastName}, {c.displayName.replace(` ${c.lastName}`, '')}
                          </Link>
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
                    <td>{ageFrom(c.dateOfBirth) ?? <span className="muted">—</span>}</td>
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
