import { useMemo, useState, type FormEvent } from 'react';
import { api, ApiError } from '../lib/api';
import { idTypeLabels, maritalLabels, statusLabels } from '../lib/format';
import { saIdDateOfBirth, saIdProblem } from '../lib/saId';
import type { ClientDetail, ClientInput, ClientStatus, IdType, MaritalStatus, User } from '../lib/types';
import { useLoad } from '../lib/useLoad';
import { ErrorAlert, Field } from './ui';

type FormState = Record<keyof Omit<ClientInput, 'version'>, string>;

function toForm(c?: ClientDetail): FormState {
  return {
    status: c?.status ?? 'PROSPECT',
    title: c?.title ?? '',
    firstName: c?.firstName ?? '',
    middleNames: c?.middleNames ?? '',
    lastName: c?.lastName ?? '',
    preferredName: c?.preferredName ?? '',
    idType: c?.idType ?? 'SA_ID',
    idNumber: c?.idNumber ?? '',
    dateOfBirth: c?.dateOfBirth ?? '',
    taxNumber: c?.taxNumber ?? '',
    email: c?.email ?? '',
    mobile: c?.mobile ?? '',
    maritalStatus: c?.maritalStatus ?? '',
    adviserId: c?.adviserId ?? '',
  };
}

function toInput(f: FormState, version?: number): ClientInput {
  const blank = (s: string) => (s.trim() === '' ? undefined : s.trim());
  return {
    status: f.status as ClientStatus,
    title: blank(f.title),
    firstName: f.firstName.trim(),
    middleNames: blank(f.middleNames),
    lastName: f.lastName.trim(),
    preferredName: blank(f.preferredName),
    idType: blank(f.idNumber) ? (f.idType as IdType) : undefined,
    idNumber: blank(f.idNumber),
    dateOfBirth: blank(f.dateOfBirth),
    taxNumber: blank(f.taxNumber),
    email: blank(f.email),
    mobile: blank(f.mobile),
    maritalStatus: (blank(f.maritalStatus) as MaritalStatus | undefined) ?? undefined,
    adviserId: blank(f.adviserId),
    version,
  };
}

export function ClientForm({
  client,
  onSaved,
  onCancel,
}: {
  client?: ClientDetail;
  onSaved: (client: ClientDetail) => void;
  onCancel: () => void;
}) {
  const [form, setForm] = useState<FormState>(() => toForm(client));
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const [touchedId, setTouchedId] = useState(false);
  const { data: users } = useLoad(() => api.get<User[]>('/users'), []);
  const advisers = useMemo(
    () => (users ?? []).filter((u) => u.active && (u.role === 'ADVISER' || u.role === 'PRACTICE_MANAGER')),
    [users],
  );

  const set = (key: keyof FormState) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }));

  const idProblem = form.idType === 'SA_ID' && form.idNumber.trim() ? saIdProblem(form.idNumber) : null;
  const derivedDob = form.idType === 'SA_ID' && !idProblem && form.idNumber.trim() ? saIdDateOfBirth(form.idNumber) : null;
  const fieldError = (k: string) => error?.fields[k];

  async function submit(e: FormEvent) {
    e.preventDefault();
    setTouchedId(true);
    if (idProblem) return;
    setBusy(true);
    setError(null);
    try {
      const input = toInput(form, client?.version);
      if (derivedDob) input.dateOfBirth = derivedDob;
      const saved = client
        ? await api.put<ClientDetail>(`/clients/${client.id}`, input)
        : await api.post<ClientDetail>('/clients', input);
      onSaved(saved);
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, String(err)));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="card" onSubmit={submit} noValidate>
      {error && (
        <div style={{ padding: '16px 20px 0' }}>
          <ErrorAlert error={error} />
        </div>
      )}
      <div className="form-section">
        <h3>Name</h3>
        <div className="grid-3">
          <Field label="Title" htmlFor="title">
            <input id="title" value={form.title} onChange={set('title')} placeholder="e.g. Ms, Dr" />
          </Field>
          <Field label="First name" htmlFor="firstName" error={fieldError('firstName')}>
            <input id="firstName" value={form.firstName} onChange={set('firstName')} required aria-invalid={!!fieldError('firstName')} />
          </Field>
          <Field label="Middle names" htmlFor="middleNames">
            <input id="middleNames" value={form.middleNames} onChange={set('middleNames')} />
          </Field>
          <Field label="Last name" htmlFor="lastName" error={fieldError('lastName')}>
            <input id="lastName" value={form.lastName} onChange={set('lastName')} required aria-invalid={!!fieldError('lastName')} />
          </Field>
          <Field label="Preferred name" htmlFor="preferredName" hint="What the client likes to be called">
            <input id="preferredName" value={form.preferredName} onChange={set('preferredName')} />
          </Field>
        </div>
      </div>

      <div className="form-section">
        <h3>Identity</h3>
        <div className="grid-3">
          <Field label="ID type" htmlFor="idType">
            <select id="idType" value={form.idType} onChange={set('idType')}>
              {Object.entries(idTypeLabels).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
          </Field>
          <Field
            label={form.idType === 'SA_ID' ? 'SA ID number' : 'Passport number'}
            htmlFor="idNumber"
            error={touchedId && idProblem ? idProblem : undefined}
            hint={derivedDob ? 'Valid. Date of birth taken from the ID number.' : undefined}
          >
            <input
              id="idNumber"
              value={form.idNumber}
              onChange={set('idNumber')}
              onBlur={() => setTouchedId(true)}
              inputMode={form.idType === 'SA_ID' ? 'numeric' : 'text'}
              aria-invalid={touchedId && !!idProblem}
              className="mono"
            />
          </Field>
          <Field label="Date of birth" htmlFor="dateOfBirth">
            <input
              id="dateOfBirth"
              type="date"
              value={derivedDob ?? form.dateOfBirth}
              onChange={set('dateOfBirth')}
              disabled={!!derivedDob}
            />
          </Field>
          <Field label="Income tax number" htmlFor="taxNumber" error={fieldError('taxNumber')}>
            <input id="taxNumber" value={form.taxNumber} onChange={set('taxNumber')} inputMode="numeric" className="mono" />
          </Field>
          <Field label="Marital status" htmlFor="maritalStatus">
            <select id="maritalStatus" value={form.maritalStatus} onChange={set('maritalStatus')}>
              <option value="">Not recorded</option>
              {Object.entries(maritalLabels).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
          </Field>
        </div>
      </div>

      <div className="form-section">
        <h3>Contact</h3>
        <div className="grid-3">
          <Field label="Email" htmlFor="email" error={fieldError('email')}>
            <input id="email" type="email" value={form.email} onChange={set('email')} aria-invalid={!!fieldError('email')} />
          </Field>
          <Field label="Mobile" htmlFor="mobile" error={fieldError('mobile')}>
            <input id="mobile" type="tel" value={form.mobile} onChange={set('mobile')} placeholder="082 555 0123" aria-invalid={!!fieldError('mobile')} />
          </Field>
        </div>
      </div>

      <div className="form-section">
        <h3>Practice</h3>
        <div className="grid-3">
          <Field label="Status" htmlFor="status">
            <select id="status" value={form.status} onChange={set('status')}>
              {Object.entries(statusLabels).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Adviser" htmlFor="adviserId">
            <select id="adviserId" value={form.adviserId} onChange={set('adviserId')}>
              <option value="">Unassigned</option>
              {advisers.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.fullName}
                </option>
              ))}
            </select>
          </Field>
        </div>
      </div>

      <div className="form-actions">
        <button type="button" className="btn" onClick={onCancel}>
          Cancel
        </button>
        <button type="submit" className="btn btn-primary" disabled={busy || !form.firstName.trim() || !form.lastName.trim()}>
          {busy ? 'Saving…' : client ? 'Save changes' : 'Create client'}
        </button>
      </div>
    </form>
  );
}
