import { useEffect, useMemo, useState } from 'react';
import Banner, { ErrorBanner } from '../components/Banner.jsx';
import Rating from '../components/Rating.jsx';
import SkillEditor from '../components/SkillEditor.jsx';
import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { formatStamp, timezones } from '../lib/time.js';

export default function ProfilePage() {
  const { user, setUser } = useAuth();
  const [form, setForm] = useState({ displayName: user.displayName, bio: user.bio, timezone: user.timezone });
  const [error, setError] = useState(null);
  const [saved, setSaved] = useState(false);
  const [busy, setBusy] = useState(false);
  const [reviews, setReviews] = useState([]);
  const zones = useMemo(() => timezones(user.timezone), [user.timezone]);

  // Ratings may have changed since sign-in.
  useEffect(() => {
    let active = true;
    Promise.all([api.me(), api.reviews(user.id)])
      .then(([me, list]) => {
        if (!active) return;
        setUser(me);
        setReviews(list);
      })
      .catch((e) => active && setError(e));
    return () => {
      active = false;
    };
  }, [user.id, setUser]);

  const set = (field) => (e) => {
    setSaved(false);
    setForm({ ...form, [field]: e.target.value });
  };

  async function save(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      setUser(await api.updateMe(form));
      setSaved(true);
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }

  const updateSkills = (list) => (change) => setUser((u) => ({ ...u, [list]: change(u[list]) }));

  return (
    <>
      <div className="page-head">
        <h1>Profile</h1>
        <Rating average={user.averageRating} count={user.ratingCount} />
      </div>
      <div className="two-col">
        <SkillEditor kind="TEACH" title="Teach" hint="Skills you can help someone with."
          skills={user.teach} onChange={updateSkills('teach')} />
        <SkillEditor kind="LEARN" title="Learn" hint="Skills you want in return."
          skills={user.learn} onChange={updateSkills('learn')} />
      </div>
      <form className="panel stack" onSubmit={save}>
        <h2>About you</h2>
        <ErrorBanner error={error} />
        <div className="two-col">
          <label>
            Display name
            <input required maxLength={80} value={form.displayName} onChange={set('displayName')} />
          </label>
          <label>
            Timezone
            <select value={form.timezone} onChange={set('timezone')}>
              {zones.map((z) => <option key={z}>{z}</option>)}
            </select>
          </label>
        </div>
        <label>
          Bio
          <textarea rows={4} maxLength={1000} value={form.bio} onChange={set('bio')}
            placeholder="What are you working on? How do you like to learn?" />
        </label>
        <div className="actions">
          <button className="primary" disabled={busy}>Save profile</button>
          {saved && <Banner kind="success">Profile saved.</Banner>}
        </div>
      </form>
      <section>
        <h2>Reviews about you</h2>
        {reviews.length === 0 && <p className="muted">Reviews appear here after your first completed session.</p>}
        <ul className="reviews">
          {reviews.map((r) => (
            <li key={r.id} className="panel">
              <span className="rating" aria-label={`${r.rating} out of 5`}>{'★'.repeat(r.rating)}</span>
              <p>{r.comment || <span className="muted">No comment</span>}</p>
              <span className="muted small">{r.reviewerName}, {formatStamp(r.createdAt, user.timezone)}</span>
            </li>
          ))}
        </ul>
      </section>
    </>
  );
}
