import { useState } from 'react';
import { api, ApiError } from '../lib/api';
import { useAuth } from '../lib/auth';
import { formatDate, formatDateTime } from '../lib/format';
import type { ClientDetail } from '../lib/types';
import { ErrorAlert, Field, Modal } from './ui';

/**
 * How long the firm must keep this client's records, legal holds, and erasure once the retention
 * period has passed. Erasure anonymises the record, deletes fact finds and redacts the history.
 */
export function RetentionPanel({ client, onChanged }: { client: ClientDetail; onChanged: (c: ClientDetail) => void }) {
  const { can } = useAuth();
  const r = client.retention;
  const [reason, setReason] = useState('');
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);

  async function setHold(hold: boolean) {
    setBusy(true);
    setError(null);
    try {
      onChanged(await api.put<ClientDetail>(`/clients/${client.id}/legal-hold`, { hold, reason: hold ? reason : undefined }));
      setReason('');
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    } finally {
      setBusy(false);
    }
  }

  if (r.erasedAt) {
    return (
      <div className="card card-pad stack">
        <h2>Personal information erased</h2>
        <p className="muted" style={{ margin: 0 }}>
          Erased on {formatDateTime(r.erasedAt)}. The record is kept as an anonymous placeholder so that links and
          totals stay consistent. Its history shows only that an erasure took place.
        </p>
      </div>
    );
  }

  return (
    <div className="card">
      <div className="card-pad stack">
        <ErrorAlert error={error} />
        <h2>Retention</h2>
        <dl className="dl">
          <dt>Retention period</dt>
          <dd>{r.retentionYears} years after the relationship ends</dd>
          <dt>Relationship ended</dt>
          <dd>{r.relationshipEndedOn ? formatDate(r.relationshipEndedOn) : <span className="muted">Still a client</span>}</dd>
          <dt>Keep until</dt>
          <dd>{r.retainUntil ? formatDate(r.retainUntil) : <span className="muted">—</span>}</dd>
          <dt>Legal hold</dt>
          <dd>{r.legalHold ? <span className="badge badge-amber">On hold: {r.legalHoldReason}</span> : <span className="muted">None</span>}</dd>
        </dl>
        {r.erasable ? (
          <div className="alert alert-warn">The retention period has passed. This client's personal information can be erased.</div>
        ) : (
          <p className="muted" style={{ margin: 0 }}>{r.reason}</p>
        )}

        {can('RETENTION_MANAGE') &&
          (r.legalHold ? (
            <div>
              <button className="btn" onClick={() => setHold(false)} disabled={busy}>
                Release legal hold
              </button>
            </div>
          ) : (
            <div className="row" style={{ alignItems: 'flex-end' }}>
              <Field label="Place a legal hold" htmlFor="hold-reason" hint="For a complaint, dispute, investigation or court order">
                <input id="hold-reason" value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Reason" maxLength={500} />
              </Field>
              <button className="btn" onClick={() => setHold(true)} disabled={busy || !reason.trim()}>
                Place hold
              </button>
            </div>
          ))}
      </div>
      {can('CLIENT_ERASE') && r.erasable && (
        <div className="form-actions">
          <button className="btn btn-danger" onClick={() => setConfirming(true)}>
            Erase personal information…
          </button>
        </div>
      )}
      {confirming && (
        <EraseConfirm
          client={client}
          onClose={() => setConfirming(false)}
          onErased={(c) => {
            setConfirming(false);
            onChanged(c);
          }}
        />
      )}
    </div>
  );
}

function EraseConfirm({
  client,
  onClose,
  onErased,
}: {
  client: ClientDetail;
  onClose: () => void;
  onErased: (c: ClientDetail) => void;
}) {
  const [typed, setTyped] = useState('');
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const matches = typed.trim().toLowerCase() === client.displayName.trim().toLowerCase();

  async function erase() {
    setBusy(true);
    setError(null);
    try {
      onErased(await api.post<ClientDetail>(`/clients/${client.id}/erase`, {}));
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
      setBusy(false);
    }
  }

  return (
    <Modal title="Erase personal information" onClose={onClose}>
      <div className="modal-body">
        <ErrorAlert error={error} />
        <p style={{ marginTop: 0 }}>This cannot be undone. Selvedge will:</p>
        <ul>
          <li>replace the name, identity numbers and contact details with an anonymous placeholder;</li>
          <li>delete every fact find and fact find version;</li>
          <li>remove the client from their household and from trusts and companies;</li>
          <li>blank the details of every history entry about this client.</li>
        </ul>
        <p className="muted small">
          Documents, search indexes and backups outside Selvedge are not reached by this step.
        </p>
        <Field label={`Type ${client.displayName} to confirm`} htmlFor="erase-confirm">
          <input id="erase-confirm" value={typed} onChange={(e) => setTyped(e.target.value)} autoComplete="off" autoFocus />
        </Field>
      </div>
      <div className="form-actions">
        <button className="btn" onClick={onClose}>
          Cancel
        </button>
        <button className="btn btn-danger" onClick={erase} disabled={!matches || busy}>
          {busy ? 'Erasing…' : 'Erase'}
        </button>
      </div>
    </Modal>
  );
}
