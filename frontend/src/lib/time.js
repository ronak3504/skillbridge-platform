/** Every time in the UI is shown and entered in the timezone from the user's profile. */

export const browserTimezone = () => Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';

export function timezones(current) {
  const all = new Set(Intl.supportedValuesOf('timeZone'));
  all.add('UTC');
  if (current) all.add(current);
  return [...all].sort();
}

function wallClock(date, timeZone) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone, hourCycle: 'h23',
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit',
  }).formatToParts(date);
  return Object.fromEntries(parts.map((p) => [p.type, p.value]));
}

function offsetMs(utcMs, timeZone) {
  const w = wallClock(new Date(utcMs), timeZone);
  return Date.UTC(w.year, w.month - 1, w.day, w.hour, w.minute, w.second) - Math.floor(utcMs / 1000) * 1000;
}

/** Reads a datetime-local value ("2027-01-15T18:30") as wall-clock time in the given zone. */
export function inputToIso(value, timeZone) {
  const asUtc = Date.parse(`${value}:00Z`);
  // The second pass corrects guesses that land on the other side of a DST change.
  const guess = asUtc - offsetMs(asUtc, timeZone);
  return new Date(asUtc - offsetMs(guess, timeZone)).toISOString();
}

export function dateToInput(date, timeZone) {
  const w = wallClock(date, timeZone);
  return `${w.year}-${w.month}-${w.day}T${w.hour}:${w.minute}`;
}

export function formatRange(startIso, endIso, timeZone) {
  const date = new Intl.DateTimeFormat(undefined, { timeZone, weekday: 'short', day: 'numeric', month: 'short' });
  const time = new Intl.DateTimeFormat(undefined, { timeZone, hour: '2-digit', minute: '2-digit' });
  const start = new Date(startIso);
  return { date: date.format(start), time: `${time.format(start)} – ${time.format(new Date(endIso))}` };
}

export function formatStamp(iso, timeZone) {
  const at = new Date(iso);
  const day = new Intl.DateTimeFormat('en-CA', { timeZone });
  const sameDay = day.format(at) === day.format(new Date());
  return new Intl.DateTimeFormat(undefined, {
    timeZone, hour: '2-digit', minute: '2-digit', ...(sameDay ? {} : { day: 'numeric', month: 'short' }),
  }).format(at);
}
