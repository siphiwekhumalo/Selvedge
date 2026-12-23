import { useState, type FormEvent } from 'react';
import { api, ApiError, query } from '../lib/api';
import { relationshipLabels } from '../lib/format';
import type { ClientSummary, Household, Page, Relationship } from '../lib/types';
import { useDebounced, useLoad } from '../lib/useLoad';
import { Avatar, ErrorAlert, Field, Modal, SearchIcon } from './ui';

interface Row {
  clientId: string;
  displayName: string;
  relationship: Relationship;
}

/** Create or edit a household. Exactly one member is primary; a client may be in one household. */
export function HouseholdEditor({
  household,
  seed,
  onClose,
  onSaved,
}: {
  household?: Household;
  seed?: { clientId: string; displayName: string };
  onClose: () => void;
  onSaved: (h: Household) => void;
}) {
  const [name, setName] = useState(household?.name ?? (seed ? seed.displayName.split(' ').slice(-1)[0] + ' household' : ''));
  const [rows, setRows] = useState<Row[]>(
    household?.members.map((m) => ({ ...m })) ??
      (seed ? [{ clientId: seed.clientId, displayName: seed.displayName, relationship: 'PRIMARY' }] : []),
  );
  const [search, setSearch] = useState('');
  const q = useDebounced(search);
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const { data: results } = useLoad(
    () => (q.trim() ? api.post<Page<ClientSummary>>(`/clients/search${query({ size: 8 })}`, { q, kind: 'INDIVIDUAL' }) : Promise.resolve(undefined)),
    [q],
  );

  function add(c: ClientSummary) {
    if (rows.some((r) => r.clientId === c.id)) return;
    setRows((rs) => [
      ...rs,
      { clientId: c.id, displayName: c.displayName, relationship: rs.length === 0 ? 'PRIMARY' : 'SPOUSE' },
    ]);
    setSearch('');
  }

  function setRelationship(clientId: string, relationship: Relationship) {
    setRows((rs) =>
      rs.map((r) => {
        if (r.clientId === clientId) return { ...r, relationship };
        // Choosing a new primary demotes the old one.
        if (relationship === 'PRIMARY' && r.relationship === 'PRIMARY') return { ...r, relationship: 'SPOUSE' };
        return r;
      }),
    );
  }

  // An existing household shown without a primary keeps its primary member as it is.
  const keepsPrimary = !!household && !household.members.some((m) => m.relationship === 'PRIMARY');
  const primaries = rows.filter((r) => r.relationship === 'PRIMARY').length;
  const problem =
    rows.length === 0
      ? 'Add at least one member.'
      : keepsPrimary
        ? primaries > 0
          ? 'This household already has a primary member.'
          : null
        : primaries !== 1
          ? 'Choose exactly one primary member.'
          : null;

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (problem) return;
    setBusy(true);
    setError(null);
    const body = {
      name,
      members: rows.map((r) => ({ clientId: r.clientId, relationship: r.relationship })),
      version: household?.version,
    };
    try {
      const saved = household
        ? await api.put<Household>(`/households/${household.id}`, body)
        : await api.post<Household>('/households', body);
      onSaved(saved);
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title={household ? 'Edit household' : 'New household'} onClose={onClose}>
      <form onSubmit={submit}>
        <div className="modal-body">
          <ErrorAlert error={error} />
          <Field label="Household name" htmlFor="hh-name">
            <input id="hh-name" value={name} onChange={(e) => setName(e.target.value)} required autoFocus />
          </Field>

          <div className="field">
            <label>Members</label>
            {rows.length === 0 && <div className="muted small">No members yet. Search below to add clients.</div>}
            {rows.map((r) => (
              <div key={r.clientId} className="row" style={{ flexWrap: 'nowrap' }}>
                <Avatar name={r.displayName} />
                <span style={{ flex: 1 }}>{r.displayName}</span>
                <select
                  aria-label={`Relationship for ${r.displayName}`}
                  value={r.relationship}
                  onChange={(e) => setRelationship(r.clientId, e.target.value as Relationship)}
                  style={{ width: 150 }}
                >
                  {Object.entries(relationshipLabels).map(([v, l]) => (
                    <option key={v} value={v}>
                      {l}
                    </option>
                  ))}
                </select>
                <button
                  type="button"
                  className="btn btn-ghost btn-sm"
                  onClick={() => setRows((rs) => rs.filter((x) => x.clientId !== r.clientId))}
                  aria-label={`Remove ${r.displayName}`}
                >
                  Remove
                </button>
              </div>
            ))}
          </div>

          <div className="field">
            <label htmlFor="hh-search">Add a client</label>
            <div className="search" style={{ maxWidth: 'none' }}>
              <SearchIcon />
              <input id="hh-search" type="search" placeholder="Search by name" value={search} onChange={(e) => setSearch(e.target.value)} />
            </div>
            {results && results.items.length > 0 && (
              <div className="picker">
                {results.items
                  .filter((c) => !rows.some((r) => r.clientId === c.id))
                  .map((c) => (
                    <button type="button" key={c.id} onClick={() => add(c)}>
                      <Avatar name={c.displayName} />
                      <span style={{ flex: 1 }}>{c.displayName}</span>
                      <span className="muted small">{c.adviserName}</span>
                    </button>
                  ))}
              </div>
            )}
            {results && results.items.length === 0 && <span className="hint">No clients match “{q}”.</span>}
          </div>
          {problem && rows.length > 0 && <div className="alert alert-warn">{problem}</div>}
        </div>
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Cancel
          </button>
          <button type="submit" className="btn btn-primary" disabled={busy || !!problem || !name.trim()}>
            {busy ? 'Saving…' : household ? 'Save household' : 'Create household'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
