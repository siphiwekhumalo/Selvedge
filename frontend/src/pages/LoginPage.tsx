import { useState, type FormEvent } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../lib/auth';
import { ApiError } from '../lib/api';
import { ErrorAlert, Field } from '../components/ui';

const showDemo = import.meta.env.DEV || import.meta.env.VITE_DEMO === 'true';

const demoAccounts = [
  ['thandi', 'Practice manager'],
  ['pieter', 'Adviser'],
  ['ayesha', 'Adviser'],
  ['sipho', 'Paraplanner'],
  ['lerato', 'Compliance'],
] as const;

export function LoginPage() {
  const { user, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const from = (location.state as { from?: string } | null)?.from ?? '/clients';
  if (user) return <Navigate to={from} replace />;

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await login(email, password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(err instanceof ApiError ? err : new ApiError(0, 'Sign-in failed.'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="login">
      <div className="login-art">
        <div className="brand" style={{ padding: 0, border: 0 }}>
          <span className="brand-mark">S</span>
          <span>
            <div className="brand-name">Selvedge</div>
            <div className="brand-product">Advice</div>
          </span>
        </div>
        <div>
          <h1>One client record for the whole advice practice.</h1>
          <p>Client files, households and a complete audit trail — built for South African advice firms.</p>
        </div>
        <div className="small" style={{ color: '#8ea3bf' }}>Your firm's data is kept separate from every other firm's.</div>
      </div>
      <div className="login-form">
        <form onSubmit={submit} noValidate>
          <div>
            <h1>Sign in</h1>
            <p className="muted" style={{ margin: '6px 0 0' }}>Use your work email address.</p>
          </div>
          <ErrorAlert error={error} />
          <Field label="Email" htmlFor="email">
            <input id="email" type="email" autoComplete="username" value={email} onChange={(e) => setEmail(e.target.value)} required autoFocus />
          </Field>
          <Field label="Password" htmlFor="password">
            <input id="password" type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required />
          </Field>
          <button className="btn btn-primary" type="submit" disabled={busy || !email || !password} style={{ justifyContent: 'center' }}>
            {busy ? 'Signing in…' : 'Sign in'}
          </button>
          {showDemo && (
            <div className="demo-hint">
              <strong>Demo practice.</strong> Password <span className="mono">selvedge-demo-2027</span> for:
              <div className="row" style={{ marginTop: 6, gap: 6 }}>
                {demoAccounts.map(([name, role]) => (
                  <button
                    key={name}
                    type="button"
                    className="btn btn-sm"
                    title={role}
                    onClick={() => {
                      setEmail(`${name}@kloofstreet.example`);
                      setPassword('selvedge-demo-2027');
                    }}
                  >
                    {name} · {role}
                  </button>
                ))}
              </div>
            </div>
          )}
        </form>
      </div>
    </div>
  );
}
