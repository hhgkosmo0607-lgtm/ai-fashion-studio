import * as SecureStore from 'expo-secure-store';
import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { Platform } from 'react-native';

/** Where the server is and the session token for it. Kept in the phone's secure storage. */
export type Connection = { url: string; token: string };

const KEY = 'closet.connection';

async function read(): Promise<Connection | null> {
  try {
    const raw = Platform.OS === 'web' ? globalThis.localStorage?.getItem(KEY) : await SecureStore.getItemAsync(KEY);
    return raw ? (JSON.parse(raw) as Connection) : null;
  } catch {
    return null;
  }
}

async function write(value: Connection | null) {
  if (Platform.OS === 'web') {
    if (value) globalThis.localStorage?.setItem(KEY, JSON.stringify(value));
    else globalThis.localStorage?.removeItem(KEY);
  } else if (value) await SecureStore.setItemAsync(KEY, JSON.stringify(value));
  else await SecureStore.deleteItemAsync(KEY);
}

/** "192.168.0.5:8080" → "http://192.168.0.5:8080"; a trailing slash is dropped. */
export function normalizeUrl(input: string): string {
  const trimmed = input.trim().replace(/\/+$/, '');
  if (!trimmed) return '';
  return /^https?:\/\//i.test(trimmed) ? trimmed : `http://${trimmed}`;
}

type State = {
  loading: boolean;
  connection: Connection | null;
  connect: (url: string, password: string) => Promise<void>;
  disconnect: () => Promise<void>;
};

const ServerContext = createContext<State | null>(null);

export class ConnectError extends Error {
  constructor(readonly reason: 'UNREACHABLE' | 'WRONG_PASSWORD' | 'PAUSED' | 'NOT_THIS_APP') {
    super(reason);
  }
}

export function ServerProvider({ children }: { children: ReactNode }) {
  const [loading, setLoading] = useState(true);
  const [connection, setConnection] = useState<Connection | null>(null);

  useEffect(() => {
    read().then((saved) => {
      setConnection(saved);
      setLoading(false);
    });
  }, []);

  const value = useMemo<State>(
    () => ({
      loading,
      connection,
      async connect(rawUrl, password) {
        const url = normalizeUrl(rawUrl);
        let response: Response;
        try {
          response = await fetch(`${url}/api/v1/auth/app-login`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
            body: JSON.stringify({ password }),
          });
        } catch {
          throw new ConnectError('UNREACHABLE');
        }
        if (response.status === 401) throw new ConnectError('WRONG_PASSWORD');
        if (response.status === 429) throw new ConnectError('PAUSED');
        const body = response.ok ? await response.json().catch(() => null) : null;
        if (!body || typeof body.token !== 'string') throw new ConnectError('NOT_THIS_APP');
        const next = { url, token: body.token as string };
        await write(next);
        setConnection(next);
      },
      async disconnect() {
        await write(null);
        setConnection(null);
      },
    }),
    [loading, connection],
  );
  return <ServerContext.Provider value={value}>{children}</ServerContext.Provider>;
}

export function useServer(): State {
  const state = useContext(ServerContext);
  if (!state) throw new Error('ServerProvider is missing');
  return state;
}
