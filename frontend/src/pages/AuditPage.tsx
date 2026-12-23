import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, query } from '../lib/api';
import { actionLabel, formatDateTime } from '../lib/format';
import type { AuditEvent, Page } from '../lib/types';
import { useLoad } from '../lib/useLoad';
import { AuditChanges } from '../components/AuditChanges';
import { Empty, ErrorAlert, Loading, Pager } from '../components/ui';

const entityTypes = [
  ['', 'Everything'],
  ['CLIENT', 'Clients'],
  ['HOUSEHOLD', 'Households'],
  ['USER', 'Users and sign-ins'],
] as const;

export function AuditPage() {
  const [entityType, setEntityType] = useState('');
  const [page, setPage] = useState(0);
  const { data, error, loading } = useLoad(
    () => api.get<Page<AuditEvent>>(`/audit${query({ entityType, page, size: 50 })}`),
    [entityType, page],
  );

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Audit log</h1>
          <div className="sub">Every change to client records, households and users, and every time a client file was opened. Entries cannot be edited or deleted.</div>
        </div>
      </div>
      <div className="card">
        <div className="card-head">
          <select
            aria-label="Show"
            value={entityType}
            onChange={(e) => {
              setEntityType(e.target.value);
              setPage(0);
            }}
            style={{ width: 220 }}
          >
            {entityTypes.map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </div>
        <ErrorAlert error={error} />
        {loading && !data ? (
          <Loading />
        ) : data && data.items.length === 0 ? (
          <Empty title="Nothing recorded yet" />
        ) : data ? (
          <>
            <table className="table">
              <thead>
                <tr>
                  <th style={{ width: 170 }}>When</th>
                  <th style={{ width: 170 }}>Who</th>
                  <th>What</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((e) => (
                  <tr key={e.id}>
                    <td className="muted small">{formatDateTime(e.occurredAt)}</td>
                    <td>{e.actorName ?? 'System'}</td>
                    <td>
                      <div>
                        <strong>{actionLabel(e.action)}</strong>
                        {' · '}
                        {e.entityType === 'CLIENT' && e.entityId ? <Link to={`/clients/${e.entityId}`}>{e.summary}</Link> : e.summary}
                      </div>
                      <AuditChanges changes={e.changes} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Pager page={data.page} totalPages={data.totalPages} totalItems={data.totalItems} noun="event" onPage={setPage} />
          </>
        ) : null}
      </div>
    </div>
  );
}
