import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, ApiError, query } from '../lib/api';
import { useAuth } from '../lib/auth';
import { kindLabels, ownershipRoles, partyRoleLabels, partyRolesFor } from '../lib/format';
import type { ClientDetail, ClientSummary, Page, PartyRole, RelatedParty } from '../lib/types';
import { useDebounced, useLoad } from '../lib/useLoad';
import { Avatar, Empty, ErrorAlert, Field, Loading, Modal, SearchIcon } from './ui';

/**
 * For a trust or company: its trustees, beneficiaries, directors, shareholders and so on.
 * For an individual: the trusts and companies they play a role in.
 */
export function RelatedParties({ client }: { client: ClientDetail }) {
  const { can } = useAuth();
  const entity = client.kind !== 'INDIVIDUAL';
  const [adding, setAdding] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);
  const { data, loading, error: loadError, reload } = useLoad(
    () => api.get<RelatedParty[]>(`/clients/${client.id}/related-parties`),
    [client.id],
  );
  const editable = entity && can('CLIENT_WRITE') && !client.retention.erasedAt;

  async function remove(p: RelatedParty) {
    setError(null);
    try {
      await api.delete(`/clients/${client.id}/related-parties/${p.id}`);
      reload();
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    }
  }

  if (loading && !data) return <Loading />;
  return (
    <div className="card">
      <div className="card-head">
        <h2>{entity ? 'Related parties' : 'Trusts and companies'}</h2>
        {editable && (
          <button className="btn btn-sm" onClick={() => setAdding(true)}>
            Add party
          </button>
        )}
      </div>
      <div style={{ padding: '0 20px' }}>
        <ErrorAlert error={error ?? loadError} />
      </div>
      {data && data.length === 0 && (
        <Empty title={entity ? 'No related parties yet' : 'Not linked to a trust or company'}>
          {entity
            ? `Record the ${client.kind === 'TRUST' ? 'trustees, founder and beneficiaries' : 'directors and shareholders'} as clients, then link them here.`
            : 'Links are added from the trust or company.'}
        </Empty>
      )}
      {data && data.length > 0 && (
        <table className="table">
          <tbody>
            {data.map((p) => (
              <tr key={p.id}>
                <td style={{ width: 48 }}>
                  <Avatar name={p.otherDisplayName} />
                </td>
                <td>
                  <Link to={`/clients/${p.otherClientId}`}>{p.otherDisplayName}</Link>
                  {p.otherKind !== 'INDIVIDUAL' && <span className="muted small"> {kindLabels[p.otherKind]}</span>}
                </td>
                <td>
                  <span className="badge">{partyRoleLabels[p.role]}</span>
                  {p.ownershipPercent != null && <span className="muted small"> {p.ownershipPercent}%</span>}
                </td>
                <td style={{ textAlign: 'right' }}>
                  {editable && (
                    <button className="btn btn-ghost btn-sm" onClick={() => remove(p)} aria-label={`Remove ${p.otherDisplayName}`}>
                      Remove
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {adding && entity && (
        <AddParty
          client={client}
          onClose={() => setAdding(false)}
          onAdded={() => {
            setAdding(false);
            reload();
          }}
        />
      )}
    </div>
  );
}

function AddParty({ client, onClose, onAdded }: { client: ClientDetail; onClose: () => void; onAdded: () => void }) {
  const roles = partyRolesFor[client.kind as 'TRUST' | 'COMPANY'];
  const [role, setRole] = useState<PartyRole>(roles[0]!);
  const [party, setParty] = useState<ClientSummary | null>(null);
  const [ownership, setOwnership] = useState('');
  const [search, setSearch] = useState('');
  const q = useDebounced(search);
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const { data: results } = useLoad(
    () => (q.trim() ? api.post<Page<ClientSummary>>(`/clients/search${query({ size: 8 })}`, { q }) : Promise.resolve(undefined)),
    [q],
  );
  const takesOwnership = ownershipRoles.includes(role);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!party) return;
    setBusy(true);
    setError(null);
    try {
      await api.post(`/clients/${client.id}/related-parties`, {
        relatedClientId: party.id,
        role,
        ownershipPercent: takesOwnership && ownership.trim() ? Number(ownership) : undefined,
      });
      onAdded();
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title={`Add a party to ${client.displayName}`} onClose={onClose}>
      <form onSubmit={submit}>
        <div className="modal-body">
          <ErrorAlert error={error} />
          <Field label="Role" htmlFor="party-role">
            <select id="party-role" value={role} onChange={(e) => setRole(e.target.value as PartyRole)}>
              {roles.map((r) => (
                <option key={r} value={r}>
                  {partyRoleLabels[r]}
                </option>
              ))}
            </select>
          </Field>
          {takesOwnership && (
            <Field label="Ownership (%)" htmlFor="party-ownership" hint="Optional">
              <input
                id="party-ownership"
                type="number"
                min="0.01"
                max="100"
                step="0.01"
                value={ownership}
                onChange={(e) => setOwnership(e.target.value)}
              />
            </Field>
          )}
          <div className="field">
            <label htmlFor="party-search">Client</label>
            {party ? (
              <div className="row" style={{ flexWrap: 'nowrap' }}>
                <Avatar name={party.displayName} />
                <span style={{ flex: 1 }}>{party.displayName}</span>
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => setParty(null)}>
                  Change
                </button>
              </div>
            ) : (
              <>
                <div className="search" style={{ maxWidth: 'none' }}>
                  <SearchIcon />
                  <input
                    id="party-search"
                    type="search"
                    placeholder="Search people, trusts and companies"
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    autoFocus
                  />
                </div>
                {results && results.items.length > 0 && (
                  <div className="picker">
                    {results.items
                      .filter((c) => c.id !== client.id)
                      .map((c) => (
                        <button type="button" key={c.id} onClick={() => setParty(c)}>
                          <Avatar name={c.displayName} />
                          <span style={{ flex: 1 }}>{c.displayName}</span>
                          <span className="muted small">{kindLabels[c.kind]}</span>
                        </button>
                      ))}
                  </div>
                )}
                {results && results.items.length === 0 && <span className="hint">No clients match “{q}”.</span>}
              </>
            )}
          </div>
        </div>
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Cancel
          </button>
          <button type="submit" className="btn btn-primary" disabled={busy || !party}>
            {busy ? 'Adding…' : 'Add party'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
