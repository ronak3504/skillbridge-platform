import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useAuth } from '../lib/auth.jsx';
import { formatStamp } from '../lib/time.js';
import { useSessionChat } from '../lib/useSessionChat.js';
import Banner from './Banner.jsx';

const STATUS = { connecting: 'Connecting…', live: 'Live', reconnecting: 'Reconnecting…', closed: 'Closed' };

export default function ChatDrawer({ session, onClose }) {
  const { user } = useAuth();
  const [draft, setDraft] = useState('');
  const giveBack = useCallback((body) => setDraft((d) => (d ? `${body}\n${d}` : body)), []);
  const { messages, status, error, hasOlder, send, loadOlder } = useSessionChat(session.id, user.id, giveBack);
  const logRef = useRef(null);
  const inputRef = useRef(null);
  const newestId = messages.at(-1)?.id;

  // Follow new messages, but stay put when older history is added above.
  useLayoutEffect(() => {
    logRef.current.scrollTop = logRef.current.scrollHeight;
  }, [newestId]);

  useEffect(() => {
    inputRef.current.focus();
    const onKey = (e) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  function submit(event) {
    event.preventDefault();
    const body = draft.trim();
    if (body && send(body)) setDraft('');
  }

  return (
    <aside className="drawer" aria-label={`Chat with ${session.peer.displayName}`}>
      <div className="drawer-head">
        <div>
          <h2>{session.peer.displayName}</h2>
          <span className={`connection ${status}`} role="status">{STATUS[status]}</span>
        </div>
        <button className="quiet" onClick={onClose} aria-label="Close chat">✕</button>
      </div>
      <div className="chat-log" ref={logRef} role="log" aria-label="Messages" tabIndex={0}>
        {hasOlder && <button className="quiet" onClick={loadOlder}>Load earlier messages</button>}
        {messages.length === 0 && <p className="muted">No messages yet. Say hello and agree on where to meet.</p>}
        {messages.map((m) => (
          <div key={m.id} className={`bubble ${m.senderId === user.id ? 'mine' : ''}`}>
            <div className="bubble-meta">
              <span>{m.senderId === user.id ? 'You' : m.senderName}</span>
              <time dateTime={m.sentAt}>{formatStamp(m.sentAt, user.timezone)}</time>
            </div>
            <p>{m.body}</p>
          </div>
        ))}
      </div>
      <Banner>{error}</Banner>
      <form className="chat-form" onSubmit={submit}>
        <textarea ref={inputRef} rows={2} maxLength={1000} value={draft} aria-label="Message"
          placeholder="Write a message" onChange={(e) => setDraft(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) submit(e);
          }} />
        <button className="primary" disabled={status !== 'live' || !draft.trim()}>Send</button>
      </form>
    </aside>
  );
}
