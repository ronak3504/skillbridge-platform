import { useState } from 'react';
import { api } from '../lib/api.js';
import { ErrorBanner } from './Banner.jsx';
import Dialog from './Dialog.jsx';

export default function RatingDialog({ session, onClose, onRated }) {
  const [rating, setRating] = useState(0);
  const [comment, setComment] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.review(session.id, { rating, comment });
      onRated();
    } catch (e) {
      setError(e);
      setBusy(false);
    }
  }

  return (
    <Dialog title={`Rate your session with ${session.peer.displayName}`} onClose={onClose}>
      <form className="stack" onSubmit={submit}>
        <ErrorBanner error={error} />
        <fieldset className="stars">
          <legend>Rating</legend>
          {[1, 2, 3, 4, 5].map((n) => (
            <label key={n} className={n <= rating ? 'on' : ''}>
              <input type="radio" name="rating" value={n} required checked={rating === n} onChange={() => setRating(n)}
                aria-label={`${n} out of 5`} />
              <span aria-hidden="true">★</span>
            </label>
          ))}
        </fieldset>
        <label>
          Review (optional)
          <textarea rows={3} maxLength={500} value={comment} onChange={(e) => setComment(e.target.value)} />
        </label>
        <p className="muted small">You can rate each session once, and it cannot be edited later.</p>
        <div className="actions end">
          <button type="button" className="quiet" onClick={onClose}>Close</button>
          <button className="primary" disabled={busy || !rating}>Submit rating</button>
        </div>
      </form>
    </Dialog>
  );
}
