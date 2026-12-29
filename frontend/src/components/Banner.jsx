export default function Banner({ kind = 'error', title, children, onDismiss }) {
  if (!children) return null;
  return (
    <div className={`banner ${kind}`} role={kind === 'error' || kind === 'conflict' ? 'alert' : 'status'}>
      <div>
        {title && <strong>{title} </strong>}
        {children}
      </div>
      {onDismiss && <button type="button" className="quiet" onClick={onDismiss} aria-label="Dismiss">✕</button>}
    </div>
  );
}

/** Shows an ApiError; a 409 gets its own look because the fix is to pick again, not to retry. */
export function ErrorBanner({ error, onDismiss }) {
  if (!error) return null;
  const conflict = error.status === 409;
  return (
    <Banner kind={conflict ? 'conflict' : 'error'} title={conflict ? '409 Conflict:' : undefined} onDismiss={onDismiss}>
      {error.message}
    </Banner>
  );
}
