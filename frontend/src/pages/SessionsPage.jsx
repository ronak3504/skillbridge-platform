import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import Banner, { ErrorBanner } from '../components/Banner.jsx';
import ChatDrawer from '../components/ChatDrawer.jsx';
import Pager from '../components/Pager.jsx';
import RatingDialog from '../components/RatingDialog.jsx';
import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { formatRange } from '../lib/time.js';

const TABS = {
  pending: { label: 'Pending', statuses: ['PENDING'], empty: 'No requests are waiting for an answer.' },
  confirmed: { label: 'Confirmed', statuses: ['CONFIRMED'], empty: 'No confirmed sessions yet.' },
  completed: { label: 'Completed', statuses: ['COMPLETED'], empty: 'Finished sessions appear here.' },
  cancelled: { label: 'Cancelled', statuses: ['CANCELLED', 'DECLINED'], empty: 'Nothing cancelled or declined.' },
};
const REFRESH_MS = 15000;

export default function SessionsPage() {
  const { user } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const tab = TABS[params.get('tab')] ? params.get('tab') : 'confirmed';
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [counts, setCounts] = useState({});
  const [error, setError] = useState(null);
  const [busyId, setBusyId] = useState(null);
  const [chat, setChat] = useState(null);
  const [rating, setRating] = useState(null);
  const latest = useRef(0);
  const closeChat = useCallback(() => setChat(null), []);

  const load = useCallback(async () => {
    const ticket = ++latest.current;
    const [list, totals] = await Promise.all([
      api.sessions({ status: TABS[tab].statuses.join(','), page }),
      api.sessionCounts(),
    ]);
    // Ignore answers that arrive after a newer request, for example after switching tabs.
    if (ticket !== latest.current) return;
    setResult({ tab, ...list });
    setCounts(totals);
    if (page > 0 && list.items.length === 0) setPage(page - 1);
  }, [tab, page]);

  useEffect(() => {
    load().catch(setError);
    // Picks up requests and answers from the other side; a failed refresh is retried next time.
    const timer = setInterval(() => load().catch(() => {}), REFRESH_MS);
    return () => {
      clearInterval(timer);
      latest.current++;
    };
  }, [load]);

  function openTab(key) {
    setPage(0);
    setError(null);
    setParams({ tab: key });
  }

  async function act(session, action) {
    setBusyId(session.id);
    setError(null);
    let failure = null;
    try {
      await api.sessionAction(session.id, action);
      if (action === 'cancel' && chat?.id === session.id) setChat(null);
    } catch (e) {
      failure = e;
    }
    // Refresh even after a conflict: the row on screen is out of date.
    try {
      await load();
    } catch (e) {
      failure ??= e;
    }
    setError(failure);
    setBusyId(null);
  }

  const items = result?.tab === tab ? result.items : null;

  return (
    <div className={chat ? 'with-drawer' : ''}>
      <div className="page-head">
        <h1>Sessions</h1>
        <span className="muted">Times in {user.timezone}</span>
      </div>
      <div className="segmented tabs" role="group" aria-label="Session status">
        {Object.entries(TABS).map(([key, t]) => (
          <button key={key} aria-pressed={tab === key} onClick={() => openTab(key)}>
            {t.label} <span className="count">{t.statuses.reduce((n, s) => n + (counts[s] ?? 0), 0)}</span>
          </button>
        ))}
      </div>
      <Banner kind="success" onDismiss={() => navigate(location.pathname + location.search, { replace: true })}>
        {location.state?.notice}
      </Banner>
      <ErrorBanner error={error} onDismiss={() => setError(null)} />
      {!items && !error && <p className="muted">Loading sessions…</p>}
      {items?.length === 0 && (
        <div className="empty">
          <p>{TABS[tab].empty} <Link to="/explore">Find a match</Link></p>
        </div>
      )}
      <ul className="sessions">
        {items?.map((s) => (
          <SessionRow key={s.id} session={s} zone={user.timezone} busy={busyId === s.id}
            onAction={(action) => act(s, action)} onChat={() => setChat(s)} onRate={() => setRating(s)} />
        ))}
      </ul>
      {items && <Pager page={result.page} totalPages={result.totalPages} onPage={setPage} />}
      {chat && <ChatDrawer key={chat.id} session={chat} onClose={closeChat} />}
      {rating && (
        <RatingDialog session={rating} onClose={() => setRating(null)}
          onRated={() => {
            setRating(null);
            load().catch(setError);
          }} />
      )}
    </div>
  );
}

function SessionRow({ session: s, zone, busy, onAction, onChat, onRate }) {
  const when = formatRange(s.startAt, s.endAt, zone);
  const started = Date.parse(s.startAt) <= Date.now();
  return (
    <li className="panel session">
      <div className="when">
        <strong>{when.date}</strong>
        <span>{when.time}</span>
      </div>
      <div className="what">
        <div className="card-head">
          <h2>{s.peer.displayName}</h2>
          <span className={`status ${s.status.toLowerCase()}`}>{s.status.toLowerCase()}</span>
        </div>
        <p className="exchange">
          {s.youTeach && <span>You teach <b className="teach">{s.youTeach}</b></span>}
          {s.youLearn && <span>You learn <b className="learn">{s.youLearn}</b></span>}
        </p>
        {s.note && <p className="muted">{s.requestedByYou ? 'You' : s.peer.displayName}: “{s.note}”</p>}
      </div>
      <div className="actions">
        {s.status === 'PENDING' && !s.requestedByYou && (
          <>
            <button className="primary" disabled={busy || started} onClick={() => onAction('accept')}>Accept</button>
            <button disabled={busy} onClick={() => onAction('decline')}>Decline</button>
          </>
        )}
        {s.status === 'PENDING' && s.requestedByYou && (
          <>
            <span className="muted">{started ? 'Expired' : 'Waiting for an answer'}</span>
            <button disabled={busy} onClick={() => onAction('cancel')}>Withdraw</button>
          </>
        )}
        {s.status === 'CONFIRMED' && (
          <>
            <button className="primary" onClick={onChat}>Open chat</button>
            <button disabled={busy || !started} title={started ? undefined : 'Available once the session has started'}
              onClick={() => onAction('complete')}>Mark complete</button>
            <button className="danger" disabled={busy} onClick={() => onAction('cancel')}>Cancel</button>
          </>
        )}
        {s.status === 'COMPLETED' && (
          <>
            <button onClick={onChat}>Open chat</button>
            {s.yourRating
              ? <span className="rating" aria-label={`You rated this ${s.yourRating} out of 5`}>{'★'.repeat(s.yourRating)}</span>
              : <button className="primary" onClick={onRate}>Rate session</button>}
          </>
        )}
      </div>
    </li>
  );
}
