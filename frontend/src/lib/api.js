const TOKEN_KEY = 'skillbridge.token';

let onUnauthorized = () => {};

export class ApiError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export const token = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (value) => localStorage.setItem(TOKEN_KEY, value),
  clear: () => localStorage.removeItem(TOKEN_KEY),
};

/** Called when the server rejects the stored token, so the app can return to the login screen. */
export function setUnauthorizedHandler(handler) {
  onUnauthorized = handler;
}

async function request(method, path, body, { anonymous = false } = {}) {
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (!anonymous && token.get()) headers.Authorization = `Bearer ${token.get()}`;

  let response;
  try {
    response = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    throw new ApiError(0, 'NETWORK', 'Could not reach the server. Check your connection and try again.');
  }
  const text = await response.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    // A proxy error page, for example. The status check below reports it.
  }
  if (!response.ok) {
    if (response.status === 401 && !anonymous) onUnauthorized();
    throw new ApiError(response.status, data?.code ?? 'UNKNOWN', data?.detail ?? `Request failed (${response.status}).`);
  }
  return data;
}

const query = (params) => {
  const entries = Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '');
  return entries.length ? `?${new URLSearchParams(entries)}` : '';
};

export const api = {
  login: (body) => request('POST', '/api/auth/login', body, { anonymous: true }),
  register: (body) => request('POST', '/api/auth/register', body, { anonymous: true }),
  me: () => request('GET', '/api/me'),
  updateMe: (body) => request('PUT', '/api/me', body),
  suggestSkills: (q) => request('GET', `/api/skills${query({ q })}`),
  addSkill: (body) => request('POST', '/api/me/skills', body),
  removeSkill: (id) => request('DELETE', `/api/me/skills/${id}`),
  reviews: (userId) => request('GET', `/api/users/${userId}/reviews`),
  matches: (params) => request('GET', `/api/matches${query(params)}`),
  sessions: (params) => request('GET', `/api/sessions${query(params)}`),
  sessionCounts: () => request('GET', '/api/sessions/counts'),
  book: (body) => request('POST', '/api/sessions', body),
  sessionAction: (id, action) => request('POST', `/api/sessions/${id}/${action}`),
  review: (id, body) => request('POST', `/api/sessions/${id}/review`, body),
  messages: (id, params = {}) => request('GET', `/api/sessions/${id}/messages${query(params)}`),
};
