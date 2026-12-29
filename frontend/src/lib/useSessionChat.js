import { Client } from '@stomp/stompjs';
import { useCallback, useEffect, useRef, useState } from 'react';
import { api, token } from './api.js';

const PAGE = 50;

const socketUrl = () => `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.host}/ws`;

function merge(current, incoming) {
  const byId = new Map(current.map((m) => [m.id, m]));
  for (const m of incoming) byId.set(m.id, m);
  return [...byId.values()].sort((a, b) => (a.sentAt < b.sentAt ? -1 : a.sentAt > b.sentAt ? 1 : a.id - b.id));
}

/**
 * Live chat for one session. `status` is connecting, live, reconnecting or closed.
 * `onRejected(body)` hands back the text of a message that the server refused.
 */
export function useSessionChat(sessionId, myId, onRejected) {
  const [messages, setMessages] = useState([]);
  const [status, setStatus] = useState('connecting');
  const [error, setError] = useState('');
  const [hasOlder, setHasOlder] = useState(false);
  const clientRef = useRef(null);
  const pendingRef = useRef([]);
  const rejectedRef = useRef(onRejected);

  useEffect(() => {
    rejectedRef.current = onRejected;
  });

  useEffect(() => {
    let active = true;
    let resync;
    let firstPage = true;

    const loadLatest = async () => {
      try {
        const latest = await api.messages(sessionId, { limit: PAGE });
        if (!active) return;
        setMessages((current) => merge(current, latest));
        if (firstPage) {
          firstPage = false;
          setHasOlder(latest.length === PAGE);
        }
      } catch (e) {
        if (active) setError(e.message);
      }
    };

    const client = new Client({
      // Browsers cannot set headers on a WebSocket, so the JWT travels as a subprotocol entry.
      webSocketFactory: () => new WebSocket(socketUrl(), ['v12.stomp', `bearer.${token.get()}`]),
      reconnectDelay: 2000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        if (!active) return;
        client.subscribe('/user/queue/errors', (frame) => {
          setError(JSON.parse(frame.body).message);
          const body = pendingRef.current.shift();
          if (body) rejectedRef.current(body);
        });
        client.subscribe(`/topic/sessions/${sessionId}/chat`, (frame) => {
          const message = JSON.parse(frame.body);
          if (message.senderId === myId) {
            const index = pendingRef.current.indexOf(message.body);
            if (index >= 0) pendingRef.current.splice(index, 1);
          }
          setMessages((current) => merge(current, [message]));
        });
        setStatus('live');
        setError('');
        loadLatest();
        // Covers a message sent between the history read and the subscription taking effect.
        resync = setTimeout(loadLatest, 1500);
      },
      onStompError: (frame) => {
        // The server refused this room or the login expired: retrying cannot help.
        if (!active) return;
        setError(frame.body || 'The chat was closed by the server.');
        setStatus('closed');
        client.deactivate();
      },
      onWebSocketClose: () => {
        clearTimeout(resync);
        if (!active) return;
        const unconfirmed = pendingRef.current.splice(0);
        if (unconfirmed.length) {
          setError('Connection lost while sending. Check whether your last message arrived.');
          rejectedRef.current(unconfirmed.join('\n'));
        }
        setStatus((s) => (s === 'closed' ? s : 'reconnecting'));
        // Over REST an expired token gives a clear 401, which returns the user to the login screen.
        loadLatest();
      },
    });
    clientRef.current = client;
    client.activate();

    return () => {
      active = false;
      clearTimeout(resync);
      client.deactivate();
    };
  }, [sessionId, myId]);

  const send = useCallback((body) => {
    if (!clientRef.current?.connected) return false;
    setError('');
    pendingRef.current.push(body);
    clientRef.current.publish({
      destination: `/app/sessions/${sessionId}/chat`,
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ body }),
    });
    return true;
  }, [sessionId]);

  const loadOlder = useCallback(async () => {
    try {
      const older = await api.messages(sessionId, { limit: PAGE, before: messages[0]?.id });
      setMessages((current) => merge(current, older));
      setHasOlder(older.length === PAGE);
    } catch (e) {
      setError(e.message);
    }
  }, [sessionId, messages]);

  return { messages, status, error, hasOlder, send, loadOlder };
}
