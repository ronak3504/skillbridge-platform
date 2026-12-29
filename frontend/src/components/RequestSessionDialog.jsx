import { useState } from 'react';
import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { dateToInput, formatRange, inputToIso } from '../lib/time.js';
import { ErrorBanner } from './Banner.jsx';
import Dialog from './Dialog.jsx';

const DURATIONS = [30, 45, 60, 90, 120];
const DAY = 24 * 60 * 60 * 1000;

export default function RequestSessionDialog({ match, onClose, onBooked }) {
  const { user } = useAuth();
  const zone = user.timezone;
  const [learn, setLearn] = useState(match.theyTeachYou[0]?.skillId ?? '');
  const [teach, setTeach] = useState(match.youTeachThem[0]?.skillId ?? '');
  const [start, setStart] = useState(() => `${dateToInput(new Date(Date.now() + DAY), zone).slice(0, 11)}18:00`);
  const [duration, setDuration] = useState(60);
  const [note, setNote] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.book({
        partnerId: match.userId,
        learnSkillId: learn || null,
        teachSkillId: teach || null,
        startAt: inputToIso(start, zone),
        durationMinutes: Number(duration),
        note,
      });
      onBooked();
    } catch (e) {
      setError(e);
      setBusy(false);
    }
  }

  let peerTime = null;
  if (start && match.timezone !== zone) {
    const startIso = inputToIso(start, zone);
    const endIso = new Date(Date.parse(startIso) + duration * 60000).toISOString();
    peerTime = formatRange(startIso, endIso, match.timezone);
  }

  return (
    <Dialog title={`Request a session with ${match.displayName}`} onClose={onClose}>
      <form className="stack" onSubmit={submit}>
        <ErrorBanner error={error} />
        <div className="two-col">
          <SkillSelect label="You learn" value={learn} onChange={setLearn} options={match.theyTeachYou} />
          <SkillSelect label="You teach" value={teach} onChange={setTeach} options={match.youTeachThem} />
        </div>
        <div className="two-col">
          <label>
            Starts
            <input type="datetime-local" required value={start} min={dateToInput(new Date(), zone)}
              onChange={(e) => setStart(e.target.value)} />
          </label>
          <label>
            Duration
            <select value={duration} onChange={(e) => setDuration(e.target.value)}>
              {DURATIONS.map((d) => <option key={d} value={d}>{d} minutes</option>)}
            </select>
          </label>
        </div>
        <p className="muted small">
          Times are in {zone}.
          {peerTime && ` For ${match.displayName} that is ${peerTime.date}, ${peerTime.time} (${match.timezone}).`}
        </p>
        <label>
          Note (optional)
          <textarea rows={3} maxLength={500} value={note} onChange={(e) => setNote(e.target.value)}
            placeholder="What would you like to cover?" />
        </label>
        <div className="actions end">
          <button type="button" className="quiet" onClick={onClose}>Close</button>
          <button className="primary" disabled={busy || (!learn && !teach)}>Send request</button>
        </div>
      </form>
    </Dialog>
  );
}

function SkillSelect({ label, value, onChange, options }) {
  return (
    <label>
      {label}
      <select value={value} disabled={options.length === 0}
        onChange={(e) => onChange(e.target.value ? Number(e.target.value) : '')}>
        {options.map((o) => <option key={o.skillId} value={o.skillId}>{o.name}</option>)}
        <option value="">{options.length ? 'Nothing this time' : 'No shared skill'}</option>
      </select>
    </label>
  );
}
