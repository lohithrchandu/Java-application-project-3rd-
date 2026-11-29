import { useState } from 'react';
import { api, setToken } from '../../shared/api';
import { Button, FormField } from '../../shared/components';
import { validatePassword } from '../../shared/lib/domain';

const EMPTY_FORM = {
  email: '',
  password: '',
  name: '',
  x: '',
  y: '',
  category: 'BIKE',
};

/** Login and registration form; reports an authenticated session to the app shell. */
export default function AuthScreen({ onAuthenticated, message = '' }) {
  const [mode, setMode] = useState('login');
  const [kind, setKind] = useState('CUSTOMER');
  const [form, setForm] = useState(EMPTY_FORM);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const registering = mode === 'register';

  function update(event) {
    setForm((current) => ({ ...current, [event.target.name]: event.target.value }));
  }

  async function submit(event) {
    event.preventDefault();
    setError('');
    if (registering) {
      const passwordError = validatePassword(form.password);
      if (passwordError) {
        setError(passwordError);
        return;
      }
    }
    setBusy(true);
    try {
      let result;
      if (registering) {
        const registration = { ...form, email: form.email.trim().toLowerCase() };
        if (kind === 'CUSTOMER') {
          delete registration.x;
          delete registration.y;
          delete registration.category;
        } else {
          registration.x = Number(form.x);
          registration.y = Number(form.y);
          if (kind === 'RESTAURANT') delete registration.category;
        }
        result = await api.register(kind, registration);
      } else {
        result = await api.login({ email: form.email.trim().toLowerCase(), password: form.password });
      }
      setToken(result.accessToken);
      onAuthenticated({ email: form.email.trim().toLowerCase(), role: result.role });
    } catch (cause) {
      setError(cause.message || 'We could not complete that request.');
    } finally {
      setBusy(false);
    }
  }

  function changeMode(nextMode) {
    setMode(nextMode);
    setError('');
  }

  return (
    <main className="auth-page">
      <section className="auth-art" aria-label="Gather introduction">
        <a className="auth-brand" href="/login" aria-label="Gather home">
          <span className="brand-mark" aria-hidden="true">g</span>
          <span>gather</span>
        </a>
        <div className="auth-art-copy">
          <span className="eyebrow">Good food, good mood</span>
          <h1>Your next great meal <em>is closer.</em></h1>
          <p>Find neighborhood favorites, order with ease, and let the good stuff come to you.</p>
        </div>
        <div className="food-orbits" aria-hidden="true"><span>🍋</span><span>🥑</span><span>🍅</span></div>
        <p className="auth-art-foot">Made for the moments around the table.</p>
      </section>

      <section className="auth-panel">
        <div className="auth-panel-top">
          <a className="mobile-brand" href="/login"><span className="brand-mark">g</span> gather</a>
          <span className="secure-label">Secure sign in</span>
        </div>
        <div className="auth-form-wrap">
          <span className="eyebrow">{registering ? 'Let’s get started' : 'Welcome back'}</span>
          <h2>{registering ? 'Create your account' : 'Good to see you again.'}</h2>
          <p className="muted">{registering ? 'A few details and your first order is in reach.' : 'Sign in to pick up where you left off.'}</p>
          {registering ? (
            <div className="account-type" role="group" aria-label="Account type">
              {[
                ['CUSTOMER', 'Customer'],
                ['RESTAURANT', 'Restaurant'],
                ['DELIVERY_PARTNER', 'Courier'],
              ].map(([value, label]) => (
                <button
                  key={value}
                  type="button"
                  className={kind === value ? 'selected' : ''}
                  aria-pressed={kind === value}
                  onClick={() => setKind(value)}
                >
                  {label}
                </button>
              ))}
            </div>
          ) : null}
          <form onSubmit={submit} className="auth-form">
            {registering ? (
              <FormField label="Your name">
                {({ id }) => <input id={id} autoComplete="name" name="name" value={form.name} onChange={update} maxLength="160" required />}
              </FormField>
            ) : null}
            <FormField label="Email address">
              {({ id }) => <input id={id} type="email" autoComplete="email" name="email" value={form.email} onChange={update} required />}
            </FormField>
            <FormField
              label="Password"
              hint={registering ? 'Use 8–100 characters. Your password is sent only to the backend over your configured API connection.' : undefined}
            >
              {({ id }) => (
                <input
                  id={id}
                  type="password"
                  autoComplete={registering ? 'new-password' : 'current-password'}
                  name="password"
                  value={form.password}
                  onChange={update}
                  minLength={registering ? 8 : undefined}
                  maxLength={registering ? 100 : undefined}
                  required
                />
              )}
            </FormField>
            {registering && (kind === 'RESTAURANT' || kind === 'DELIVERY_PARTNER') ? (
              <div className="coordinate-fields">
                <FormField label="Business area X">
                  {({ id }) => <input id={id} type="number" step="any" name="x" value={form.x} onChange={update} required />}
                </FormField>
                <FormField label="Area Y">
                  {({ id }) => <input id={id} type="number" step="any" name="y" value={form.y} onChange={update} required />}
                </FormField>
              </div>
            ) : null}
            {registering && kind === 'DELIVERY_PARTNER' ? (
              <FormField label="Partner category">
                {({ id }) => (
                  <select id={id} name="category" value={form.category} onChange={update}>
                    <option value="BIKE">Bike</option>
                    <option value="SCOOTER">Scooter</option>
                    <option value="BICYCLE">Bicycle</option>
                    <option value="PREMIUM">Premium</option>
                  </select>
                )}
              </FormField>
            ) : null}
            {message ? <div className="form-error" role="status">{message}</div> : null}
            {error ? <div className="form-error" role="alert">{error}</div> : null}
            <Button className="button-wide" loading={busy} type="submit">
              {registering ? 'Create account' : 'Sign in'}
            </Button>
          </form>
          <div className="auth-switch">
            {registering ? 'Already have an account?' : 'New around here?'}
            <button type="button" onClick={() => changeMode(registering ? 'login' : 'register')}>
              {registering ? 'Sign in' : 'Create an account'}
            </button>
          </div>
        </div>
        <span className="auth-copyright">Gather · Food, thoughtfully delivered</span>
      </section>
    </main>
  );
}
