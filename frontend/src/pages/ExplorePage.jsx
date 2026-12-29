import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ErrorBanner } from '../components/Banner.jsx';
import Pager from '../components/Pager.jsx';
import Rating from '../components/Rating.jsx';
import RequestSessionDialog from '../components/RequestSessionDialog.jsx';
import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';

const TYPES = [['', 'All'], ['RECIPROCAL', 'Reciprocal'], ['PARTIAL', 'Partial']];

export default function ExplorePage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [text, setText] = useState('');
  const [filter, setFilter] = useState({ q: '', type: '', page: 0 });
  const [result, setResult] = useState(null);
  const [error, setError] = useState(null);
  const [selected, setSelected] = useState(null);

  useEffect(() => {
    const timer = setTimeout(() => {
      setFilter((f) => (f.q === text.trim() ? f : { ...f, q: text.trim(), page: 0 }));
    }, 250);
    return () => clearTimeout(timer);
  }, [text]);

  useEffect(() => {
    let active = true;
    api.matches({ ...filter, size: 12 })
      .then((r) => {
        if (!active) return;
        setResult(r);
        setError(null);
      })
      .catch((e) => active && setError(e));
    return () => {
      active = false;
    };
  }, [filter]);

  const noSkills = user.teach.length === 0 && user.learn.length === 0;
  const filtered = filter.q || filter.type;

  return (
    <>
      <div className="page-head">
        <h1>Match explorer</h1>
        {result && <span className="muted">{result.total} {result.total === 1 ? 'peer' : 'peers'}</span>}
      </div>
      <div className="filters">
        <input type="search" value={text} onChange={(e) => setText(e.target.value)}
          placeholder="Search by skill, name or bio" aria-label="Search matches" />
        <div className="segmented" role="group" aria-label="Match type">
          {TYPES.map(([value, label]) => (
            <button key={value} aria-pressed={filter.type === value}
              onClick={() => setFilter({ ...filter, type: value, page: 0 })}>{label}</button>
          ))}
        </div>
      </div>
      <ErrorBanner error={error} />
      {!result && !error && <p className="muted">Loading matches…</p>}
      {result?.items.length === 0 && (
        <div className="empty">
          {noSkills
            ? <p>Matches come from your skills. <Link to="/profile">Add what you teach and want to learn</Link>.</p>
            : filtered
              ? <p>No matches for these filters.</p>
              : <p>Nobody complements your skills yet. <Link to="/profile">Adding more skills</Link> widens the search.</p>}
        </div>
      )}
      <div className="cards">
        {result?.items.map((m) => <MatchCard key={m.userId} match={m} onRequest={() => setSelected(m)} />)}
      </div>
      {result && <Pager page={result.page} totalPages={result.totalPages}
        onPage={(page) => setFilter({ ...filter, page })} />}
      {selected && (
        <RequestSessionDialog match={selected} onClose={() => setSelected(null)}
          onBooked={() => navigate('/sessions?tab=pending', { state: { notice: `Request sent to ${selected.displayName}.` } })} />
      )}
    </>
  );
}

function MatchCard({ match, onRequest }) {
  const reciprocal = match.type === 'RECIPROCAL';
  return (
    <article className={`panel card ${reciprocal ? 'reciprocal' : 'partial'}`}>
      <div className="card-head">
        <h2>{match.displayName}</h2>
        <span className="badge">{reciprocal ? '⇄ Reciprocal match' : '→ Partial match'}</span>
      </div>
      <div className="card-meta">
        <Rating average={match.averageRating} count={match.ratingCount} />
        <span className="muted">{match.timezone}</span>
      </div>
      <p className="bio">{match.bio || <span className="muted">No bio yet.</span>}</p>
      <dl className="swap">
        <SkillRow label="Teaches you" kind="learn" skills={match.theyTeachYou} />
        <SkillRow label="Learns from you" kind="teach" skills={match.youTeachThem} />
      </dl>
      <button className={reciprocal ? 'primary' : ''} onClick={onRequest}>Request session</button>
    </article>
  );
}

function SkillRow({ label, kind, skills }) {
  return (
    <div>
      <dt>{label}</dt>
      <dd>
        {skills.length === 0
          ? <span className="muted">Nothing on your list</span>
          : skills.map((s) => (
            <span key={s.skillId} className={`chip ${kind}`}>
              {s.name}{s.proficiency && <span className="level">{s.proficiency.toLowerCase()}</span>}
            </span>
          ))}
      </dd>
    </div>
  );
}
