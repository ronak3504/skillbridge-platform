import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ErrorBanner } from '../components/Banner.jsx';
import Logo from '../components/Logo.jsx';
import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { browserTimezone } from '../lib/time.js';

export default function AuthPage({ mode }) {
  const registering = mode === 'register';
  const { signIn } = useAuth();
  const [form, setForm] = useState({ displayName: '', email: '', password: '' });
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const set = (field) => (e) => setForm({ ...form, [field]: e.target.value });

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const { email, password } = form;
      signIn(registering
        ? await api.register({ ...form, timezone: browserTimezone() })
        : await api.login({ email, password }));
    } catch (e) {
      setError(e);
      setBusy(false);
    }
  }

  return (
    <main className="auth">
      <section className="auth-intro">
        <Logo />
        <h1>Teach what you know. Learn what you don’t.</h1>
        <p className="muted">Swap an hour of your skill for an hour of someone else’s. No fees, no courses.</p>
        <div className="swap-demo" aria-hidden="true">
          <span className="teach">Python</span><b>⇄</b><span className="learn">UI/UX Design</span>
          <span className="teach">Java</span><b>⇄</b><span className="learn">Docker</span>
          <span className="teach">DSA</span><b>⇄</b><span className="learn">React</span>
        </div>
      </section>
      <form className="panel stack" onSubmit={submit}>
        <h2>{registering ? 'Create your account' : 'Sign in'}</h2>
        <ErrorBanner error={error} />
        {registering && (
          <label>
            Display name
            <input required maxLength={80} autoComplete="name" value={form.displayName} onChange={set('displayName')} />
          </label>
        )}
        <label>
          Email
          <input type="email" required autoComplete="email" value={form.email} onChange={set('email')} />
        </label>
        <label>
          Password
          <input type="password" required minLength={registering ? 8 : undefined} maxLength={72}
            autoComplete={registering ? 'new-password' : 'current-password'}
            value={form.password} onChange={set('password')} />
        </label>
        {registering && <p className="muted small">At least 8 characters.</p>}
        <button className="primary" disabled={busy}>{registering ? 'Create account' : 'Sign in'}</button>
        <p className="muted small">
          {registering
            ? <>Already registered? <Link to="/login">Sign in</Link></>
            : <>New here? <Link to="/register">Create an account</Link></>}
        </p>
      </form>
    </main>
  );
}
