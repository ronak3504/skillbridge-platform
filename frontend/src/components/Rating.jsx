export default function Rating({ average, count }) {
  if (!count) return <span className="muted">No ratings yet</span>;
  return (
    <span className="rating" aria-label={`Rated ${average} out of 5 from ${count} ${count === 1 ? 'review' : 'reviews'}`}>
      ★ {average.toFixed(1)} <span className="muted">({count})</span>
    </span>
  );
}
