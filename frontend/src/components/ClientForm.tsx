import { useMemo, useState, type FormEvent } from 'react';
import { api, ApiError } from '../lib/api';
import { countries } from '../lib/countries';
import { idTypeLabels, kindLabels, maritalLabels, statusLabels, trustTypeLabels } from '../lib/format';
import { saIdDateOfBirth, saIdProblem } from '../lib/saId';
import type {
  ClientDetail,
  ClientInput,
  ClientKind,
  ClientStatus,
  IdType,
  MaritalStatus,
  TrustType,
  User,
} from '../lib/types';
import { useLoad } from '../lib/useLoad';
import { ErrorAlert, Field } from './ui';

type FormState = Record<keyof Omit<ClientInput, 'version'>, string>;

function toForm(c?: ClientDetail): FormState {
  return {
    kind: c?.kind ?? 'INDIVIDUAL',
    status: c?.status ?? 'PROSPECT',
    title: c?.title ?? '',
    firstName: c?.firstName ?? '',
    middleNames: c?.middleNames ?? '',
    lastName: c?.lastName ?? '',
    preferredName: c?.preferredName ?? '',
    idType: c?.idType ?? 'SA_ID',
    idNumber: c?.idNumber ?? '',
    dateOfBirth: c?.dateOfBirth ?? '',
    nationality: c?.nationality ?? '',
    passportCountry: c?.passportCountry ?? '',
    legalName: c?.legalName ?? '',
    tradingName: c?.tradingName ?? '',
    registrationNumber: c?.registrationNumber ?? '',
    registrationCountry: c?.registrationCountry ?? 'ZA',
    trustType: c?.trustType ?? '',
    taxNumber: c?.taxNumber ?? '',
    email: c?.email ?? '',
    mobile: c?.mobile ?? '',
    maritalStatus: c?.maritalStatus ?? '',
    adviserId: c?.adviserId ?? '',
  };
}

function toInput(f: FormState, version?: number): ClientInput {
  const blank = (s: string) => (s.trim() === '' ? undefined : s.trim());
  const kind = f.kind as ClientKind;
  const common: ClientInput = {
    kind,
    status: f.status as ClientStatus,
    taxNumber: blank(f.taxNumber),
    email: blank(f.email),
    mobile: blank(f.mobile),
    adviserId: blank(f.adviserId),
    version,
  };
  if (kind !== 'INDIVIDUAL') {
    return {
      ...common,
      legalName: blank(f.legalName),
      tradingName: blank(f.tradingName),
      registrationNumber: blank(f.registrationNumber),
      registrationCountry: blank(f.registrationCountry),
      trustType: kind === 'TRUST' ? (blank(f.trustType) as TrustType | undefined) : undefined,
    };
  }
  const hasId = !!blank(f.idNumber);
  return {
    ...common,
    title: blank(f.title),
    firstName: f.firstName.trim(),
    middleNames: blank(f.middleNames),
    lastName: f.lastName.trim(),
    preferredName: blank(f.preferredName),
    idType: hasId ? (f.idType as IdType) : undefined,
    idNumber: blank(f.idNumber),
    passportCountry: hasId && f.idType === 'PASSPORT' ? blank(f.passportCountry) : undefined,
    nationality: blank(f.nationality),
    dateOfBirth: blank(f.dateOfBirth),
    maritalStatus: (blank(f.maritalStatus) as MaritalStatus | undefined) ?? undefined,
  };
}

function CountrySelect({
  id,
  value,
  onChange,
  emptyLabel,
}: {
  id: string;
  value: string;
  onChange: (e: { target: { value: string } }) => void;
  emptyLabel?: string;
}) {
  return (
    <select id={id} value={value} onChange={onChange}>
      {emptyLabel !== undefined && <option value="">{emptyLabel}</option>}
      {countries.map((c) => (
        <option key={c.code} value={c.code}>
          {c.name}
        </option>
      ))}
    </select>
  );
}

const registrationHints: Record<'TRUST' | 'COMPANY', string> = {
  TRUST: "Master's reference, e.g. IT 1234/2015",
  COMPANY: 'CIPC number, e.g. 2015/123456/07',
};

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

  const kind = form.kind as ClientKind;
  const individual = kind === 'INDIVIDUAL';
  const idProblem = individual && form.idType === 'SA_ID' && form.idNumber.trim() ? saIdProblem(form.idNumber) : null;
  const derivedDob =
    individual && form.idType === 'SA_ID' && !idProblem && form.idNumber.trim() ? saIdDateOfBirth(form.idNumber) : null;
  const passportMissingCountry =
    individual && form.idType === 'PASSPORT' && form.idNumber.trim() !== '' && form.passportCountry === '';
  const fieldError = (k: string) => error?.fields[k];
  const canSubmit = individual ? form.firstName.trim() && form.lastName.trim() : form.legalName.trim();

  async function submit(e: FormEvent) {
    e.preventDefault();
    setTouchedId(true);
    if (idProblem || passportMissingCountry) return;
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

      {!client && (
        <div className="form-section">
          <h3>Type of client</h3>
          <div className="segmented" role="radiogroup" aria-label="Type of client">
            {(Object.keys(kindLabels) as ClientKind[]).map((k) => (
              <button
                key={k}
                type="button"
                role="radio"
                aria-checked={kind === k}
                className={kind === k ? 'active' : ''}
                onClick={() => setForm((f) => ({ ...f, kind: k }))}
              >
                {kindLabels[k]}
              </button>
            ))}
          </div>
        </div>
      )}

      {individual ? (
        <>
          <div className="form-section">
            <h3>Name</h3>
            <div className="grid-3">
              <Field label="Title" htmlFor="title">
                <input id="title" value={form.title} onChange={set('title')} placeholder="e.g. Ms, Dr" />
              </Field>
              <Field label="First name" htmlFor="firstName" error={fieldError('firstName')}>
                <input id="firstName" value={form.firstName} onChange={set('firstName')} required />
              </Field>
              <Field label="Middle names" htmlFor="middleNames">
                <input id="middleNames" value={form.middleNames} onChange={set('middleNames')} />
              </Field>
              <Field label="Last name" htmlFor="lastName" error={fieldError('lastName')}>
                <input id="lastName" value={form.lastName} onChange={set('lastName')} required />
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
                  autoComplete="off"
                />
              </Field>
              {form.idType === 'PASSPORT' && (
                <Field
                  label="Issued by"
                  htmlFor="passportCountry"
                  error={touchedId && passportMissingCountry ? 'Choose the country that issued the passport.' : undefined}
                >
                  <CountrySelect id="passportCountry" value={form.passportCountry} onChange={set('passportCountry')} emptyLabel="Choose a country" />
                </Field>
              )}
              <Field label="Date of birth" htmlFor="dateOfBirth">
                <input
                  id="dateOfBirth"
                  type="date"
                  value={derivedDob ?? form.dateOfBirth}
                  onChange={set('dateOfBirth')}
                  disabled={!!derivedDob}
                />
              </Field>
              <Field label="Nationality" htmlFor="nationality" hint="Defaults from the ID or passport">
                <CountrySelect id="nationality" value={form.nationality} onChange={set('nationality')} emptyLabel="Not recorded" />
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
        </>
      ) : (
        <div className="form-section">
          <h3>{kind === 'TRUST' ? 'Trust' : 'Company'}</h3>
          <div className="grid-3">
            <Field label="Registered name" htmlFor="legalName" error={fieldError('legalName')}>
              <input id="legalName" value={form.legalName} onChange={set('legalName')} required />
            </Field>
            <Field label="Trading name" htmlFor="tradingName">
              <input id="tradingName" value={form.tradingName} onChange={set('tradingName')} />
            </Field>
            {kind === 'TRUST' && (
              <Field label="Trust type" htmlFor="trustType">
                <select id="trustType" value={form.trustType} onChange={set('trustType')}>
                  <option value="">Not recorded</option>
                  {Object.entries(trustTypeLabels).map(([v, l]) => (
                    <option key={v} value={v}>
                      {l}
                    </option>
                  ))}
                </select>
              </Field>
            )}
            <Field label="Registered in" htmlFor="registrationCountry">
              <CountrySelect id="registrationCountry" value={form.registrationCountry} onChange={set('registrationCountry')} />
            </Field>
            <Field
              label={kind === 'TRUST' ? "Master's reference" : 'Registration number'}
              htmlFor="registrationNumber"
              hint={form.registrationCountry === 'ZA' ? registrationHints[kind] : undefined}
              error={fieldError('registrationNumber')}
            >
              <input id="registrationNumber" value={form.registrationNumber} onChange={set('registrationNumber')} className="mono" autoComplete="off" />
            </Field>
            <Field label="Income tax number" htmlFor="taxNumber" error={fieldError('taxNumber')}>
              <input id="taxNumber" value={form.taxNumber} onChange={set('taxNumber')} inputMode="numeric" className="mono" />
            </Field>
          </div>
        </div>
      )}

      <div className="form-section">
        <h3>Contact</h3>
        <div className="grid-3">
          <Field label="Email" htmlFor="email" error={fieldError('email')}>
            <input id="email" type="email" value={form.email} onChange={set('email')} />
          </Field>
          <Field label="Mobile" htmlFor="mobile" error={fieldError('mobile')}>
            <input id="mobile" type="tel" value={form.mobile} onChange={set('mobile')} placeholder="082 555 0123" />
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
        <button type="submit" className="btn btn-primary" disabled={busy || !canSubmit}>
          {busy ? 'Saving…' : client ? 'Save changes' : 'Create client'}
        </button>
      </div>
    </form>
  );
}
