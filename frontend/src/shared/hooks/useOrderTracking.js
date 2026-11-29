import { useCallback, useEffect, useState } from 'react';
import { Client } from '@stomp/stompjs';
import { api, getToken } from '../api';

function webSocketUrl() {
  const apiUrl = new URL(import.meta.env.VITE_API_URL || 'http://localhost:8080/api', window.location.href);
  return `${apiUrl.protocol === 'https:' ? 'wss:' : 'ws:'}//${apiUrl.host}/ws`;
}

export function useOrderTracking(orderId) {
  const [tracking, setTracking] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [revision, setRevision] = useState(0);
  const reload = useCallback(() => setRevision((value) => value + 1), []);

  useEffect(() => {
    if (!orderId) {
      setTracking(null);
      setError('');
      return undefined;
    }

    let active = true;
    setTracking(null);
    setLoading(true);
    setError('');
    api.tracking(orderId)
      .then((value) => {
        if (active) setTracking(value);
      })
      .catch((cause) => {
        if (active) setError(cause.message);
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    const client = new Client({
      brokerURL: webSocketUrl(),
      connectHeaders: { Authorization: `Bearer ${getToken()}` },
      reconnectDelay: 4000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => client.subscribe(`/topic/orders/${orderId}/location`, (frame) => {
        try {
          const point = JSON.parse(frame.body);
          setTracking((current) => current && ({
            ...current,
            currentLocation: point,
            path: [...(current.path || []), point],
          }));
        } catch (cause) {
          setError(`Could not read a live location update: ${cause.message}`);
        }
      }),
      onStompError: (frame) => setError(frame.headers.message || 'Live tracking connection failed.'),
      onWebSocketError: () => setError('Live tracking connection failed. Check your connection.'),
    });
    client.activate();

    return () => {
      active = false;
      void client.deactivate();
    };
  }, [orderId, revision]);

  return { tracking, error, loading, setError, reload };
}
