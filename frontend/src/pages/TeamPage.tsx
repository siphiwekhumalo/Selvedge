import { useState, type FormEvent } from 'react';
import { api, ApiError } from '../lib/api';
import { useAuth } from '../lib/auth';
import { formatDateTime, roleLabels } from '../lib/format';
import type { Role, User } from '../lib/types';
import { useLoad } from '../lib/useLoad';
import { Avatar, ErrorAlert, Field, Loading, Modal } from '../components/ui';

const roleHelp: Record<Role, string> = {
  PRACTICE_MANAGER: 'Manages the team, reads the audit log, and works with all unrestricted clients.',
  ADVISER: 'Works with clients and can restrict files for clients they advise.',
  PARAPLANNER: 'Prepares client records and households. Cannot restrict files.',
  COMPLIANCE: 'Reads every client file, including restricted ones, and the audit log. Cannot edit.',
};

export function TeamPage() {
  const { user: me } = useAuth();
  const { data: users, error, loading, reload } = useLoad(() => api.get<User[]>('/users'), []);
  const [adding, setAdding] = useState(false);
  const [actionError, setActionError] = useState<ApiError | null>(null);

  async function change(u: User, patch: Partial<Pick<User, 'role' | 'active'>>) {
    setActionError(null);
    try {
      await api.patch(`/users/${u.id}`, patch);
      reload();
    } catch (err) {
      setActionError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    }
  }

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Team</h1>
          <div className="sub">People in your practice and what each can do. Changes take effect immediately.</div>
        </div>
        <button className="btn btn-primary" onClick={() => setAdding(true)}>
          + Add person
        </button>
      </div>
      <div className="card">
        <ErrorAlert error={error ?? actionError} />
        {loading && !users ? (
          <Loading />
        ) : (
          <table className="table">
            <thead>
              <tr>
                <th>Person</th>
                <th style={{ width: 220 }}>Role</th>
                <th>Last sign-in</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {(users ?? []).map((u) => {
                const self = u.id === me?.id;
                return (
                  <tr key={u.id} style={{ opacity: u.active ? 1 : 0.55 }}>
                    <td>
                      <div className="row" style={{ flexWrap: 'nowrap' }}>
                        <Avatar name={u.fullName} />
                        <div>
                          <div style={{ fontWeight: 600 }}>
                            {u.fullName} {self && <span className="muted small">(you)</span>}
                          </div>
                          <div className="muted small">{u.email}</div>
                        </div>
                      </div>
                    </td>
                    <td>
                      <select
                        aria-label={`Role for ${u.fullName}`}
                        value={u.role}
                        disabled={self || !u.active}
                        onChange={(e) => change(u, { role: e.target.value as Role })}
                        title={roleHelp[u.role]}
                      >
                        {Object.entries(roleLabels).map(([v, l]) => (
                          <option key={v} value={v}>
                            {l}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td className="muted">{u.lastLoginAt ? formatDateTime(u.lastLoginAt) : 'Never'}</td>
                    <td className="num">
                      {!self &&
                        (u.active ? (
                          <button
                            className="btn btn-sm btn-danger"
                            onClick={() => window.confirm(`Deactivate ${u.fullName}? They will be signed out at once.`) && change(u, { active: false })}
                          >
                            Deactivate
                          </button>
                        ) : (
                          <button className="btn btn-sm" onClick={() => change(u, { active: true })}>
                            Reactivate
                          </button>
                        ))}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </div>
      {adding && (
        <AddPerson
          onClose={() => setAdding(false)}
          onSaved={() => {
            setAdding(false);
            reload();
          }}
        />
      )}
    </div>
  );
}

function AddPerson({ onClose, onSaved }: { onClose: () => void; onSaved: () => void }) {
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [role, setRole] = useState<Role>('ADVISER');
  const [initialPassword, setInitialPassword] = useState('');
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.post('/users', { fullName, email, role, initialPassword });
      onSaved();
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title="Add a person" onClose={onClose}>
      <form onSubmit={submit}>
        <div className="modal-body">
          <ErrorAlert error={error} />
          <Field label="Full name" htmlFor="u-name">
            <input id="u-name" value={fullName} onChange={(e) => setFullName(e.target.value)} required autoFocus />
          </Field>
          <Field label="Work email" htmlFor="u-email" error={error?.fields.email}>
            <input id="u-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
          </Field>
          <Field label="Role" htmlFor="u-role" hint={roleHelp[role]}>
            <select id="u-role" value={role} onChange={(e) => setRole(e.target.value as Role)}>
              {Object.entries(roleLabels).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Initial password" htmlFor="u-pass" hint="At least 12 characters. Share it securely; they can change it after signing in.">
            <input id="u-pass" type="text" autoComplete="off" value={initialPassword} onChange={(e) => setInitialPassword(e.target.value)} required minLength={12} className="mono" />
          </Field>
        </div>
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Cancel
          </button>
          <button type="submit" className="btn btn-primary" disabled={busy || !fullName || !email || initialPassword.length < 12}>
            {busy ? 'Adding…' : 'Add person'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
