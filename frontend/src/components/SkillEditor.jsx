import { useEffect, useId, useState } from 'react';
import { api } from '../lib/api.js';

const LEVELS = ['BEGINNER', 'INTERMEDIATE', 'ADVANCED'];

export default function SkillEditor({ kind, title, hint, skills, onChange }) {
  const [name, setName] = useState('');
  const [level, setLevel] = useState('');
  const [suggestions, setSuggestions] = useState([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const listId = useId();

  useEffect(() => {
    if (name.trim().length < 2) {
      setSuggestions([]);
      return undefined;
    }
    let active = true;
    const timer = setTimeout(async () => {
      try {
        const found = await api.suggestSkills(name.trim());
        if (active) setSuggestions(found);
      } catch {
        // Suggestions are optional; adding the skill still works.
      }
    }, 200);
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [name]);

  async function run(action) {
    setBusy(true);
    setError('');
    try {
      await action();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  const add = (event) => {
    event.preventDefault();
    run(async () => {
      const added = await api.addSkill({ name, kind, proficiency: level || null });
      onChange((current) => [...current, added]);
      setName('');
      setLevel('');
    });
  };

  const remove = (skill) => run(async () => {
    await api.removeSkill(skill.id);
    onChange((current) => current.filter((s) => s.id !== skill.id));
  });

  return (
    <section className={`panel skill-editor ${kind.toLowerCase()}`}>
      <h2>{title}</h2>
      <p className="muted">{hint}</p>
      <ul className="chips">
        {skills.map((s) => (
          <li key={s.id} className="chip">
            {s.name}
            {s.proficiency && <span className="level">{s.proficiency.toLowerCase()}</span>}
            <button type="button" disabled={busy} onClick={() => remove(s)} aria-label={`Remove ${s.name}`}>✕</button>
          </li>
        ))}
        {skills.length === 0 && <li className="muted">Nothing here yet.</li>}
      </ul>
      <form className="skill-form" onSubmit={add}>
        <input value={name} onChange={(e) => setName(e.target.value)} list={listId} required maxLength={60}
          placeholder="Add a skill" aria-label={`Skill to add to ${title}`} />
        <datalist id={listId}>
          {suggestions.map((s) => <option key={s.id} value={s.name} />)}
        </datalist>
        <select value={level} onChange={(e) => setLevel(e.target.value)} aria-label="Level">
          <option value="">Any level</option>
          {LEVELS.map((l) => <option key={l} value={l}>{l[0] + l.slice(1).toLowerCase()}</option>)}
        </select>
        <button disabled={busy || !name.trim()}>Add</button>
      </form>
      {error && <p className="field-error" role="alert">{error}</p>}
    </section>
  );
}
