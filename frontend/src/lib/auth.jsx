import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { api, setUnauthorizedHandler, token } from './api.js';

const AuthContext = createContext(null);

export const useAuth = () => useContext(AuthContext);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(() => Boolean(token.get()));
  const [loadError, setLoadError] = useState(false);

  const signOut = useCallback(() => {
    token.clear();
    setUser(null);
  }, []);

  const signIn = useCallback((result) => {
    token.set(result.token);
    setUser(result.user);
  }, []);

  const reload = useCallback(async () => {
    if (!token.get()) return;
    setLoadError(false);
    setLoading(true);
    try {
      setUser(await api.me());
    } catch (e) {
      // A 401 has already signed the user out. Anything else keeps the token for a retry.
      if (e.status !== 401) setLoadError(true);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(signOut);
    reload();
  }, [signOut, reload]);

  const value = useMemo(
    () => ({ user, setUser, loading, loadError, signIn, signOut, reload }),
    [user, loading, loadError, signIn, signOut, reload],
  );
  return <AuthContext value={value}>{children}</AuthContext>;
}
