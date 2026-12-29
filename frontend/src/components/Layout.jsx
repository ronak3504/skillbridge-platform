import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../lib/auth.jsx';
import Logo from './Logo.jsx';

export default function Layout() {
  const { user, signOut } = useAuth();
  return (
    <>
      <header className="topbar">
        <Logo />
        <nav aria-label="Main">
          <NavLink to="/explore">Explore</NavLink>
          <NavLink to="/sessions">Sessions</NavLink>
          <NavLink to="/profile">Profile</NavLink>
        </nav>
        <div className="topbar-user">
          <span className="muted">{user.displayName}</span>
          <button className="quiet" onClick={signOut}>Sign out</button>
        </div>
      </header>
      <main className="page">
        <Outlet />
      </main>
    </>
  );
}
