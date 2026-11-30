import type { components } from '@/api/schema';
import { useServer, type Connection } from '@/lib/server';

type S = components['schemas'];
export type ClosetSet = S['ClosetSetView'];
// taken from the set itself: the schema's plain "Look" and "Item" names belong to other parts of the server
export type Look = NonNullable<ClosetSet['looks']>[number];
export type LookItem = NonNullable<Look['items']>[number];
export type Pick = NonNullable<ClosetSet['picks']>[number];
export type Garment = S['GarmentView'];
export type Analysis = S['AnalysisView'];
export type StylePrefs = S['PrefsView'];

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | undefined,
    message: string,
  ) {
    super(message);
  }
}

/** What to tell the user, by the server's stable error code. */
const ERROR_KO: Record<string, string> = {
  LOCKED: '다시 연결해 주세요. 설정에서 비밀번호를 넣으면 돼요.',
  WARDROBE_INSUFFICIENT: '가진 옷이 모자라요. 상의와 하의(또는 원피스)를 2벌씩 등록해 주세요.',
  QUOTA_EXHAUSTED: 'AI 사용 한도에 닿았어요. 한도가 풀린 뒤 다시 해 주세요.',
  NETWORK: '서버에 연결할 수 없어요. 서버가 켜져 있는지, 같은 네트워크인지 확인해 주세요.',
};

export function errorText(error: unknown): string {
  if (error instanceof ApiError) return ERROR_KO[error.code ?? ''] ?? `처리하지 못했어요 (${error.code ?? error.status}).`;
  return '처리하지 못했어요.';
}

export function authHeaders(connection: Connection): Record<string, string> {
  return connection.token ? { Authorization: `Bearer ${connection.token}` } : {};
}

export function imageSource(connection: Connection, imageId: string) {
  return { uri: `${connection.url}/api/v1/images/${imageId}`, headers: authHeaders(connection) };
}

/** null for 204 (e.g. today's look is not made yet). */
export async function request<T>(connection: Connection, path: string, init?: RequestInit): Promise<T | null> {
  let response: Response;
  try {
    response = await fetch(`${connection.url}/api/v1${path}`, {
      ...init,
      headers: { Accept: 'application/json', ...authHeaders(connection), ...init?.headers },
    });
  } catch {
    throw new ApiError(0, 'NETWORK', 'network');
  }
  if (response.status === 204) return null;
  if (!response.ok) {
    const problem = await response.json().catch(() => ({}));
    throw new ApiError(response.status, problem.code, problem.detail ?? `HTTP ${response.status}`);
  }
  return (await response.json()) as T;
}

/** Calls bound to the current connection. Screens are only shown while connected. */
export function useApi() {
  const { connection } = useServer();
  if (!connection) throw new Error('not connected');
  return {
    connection,
    get: <T,>(path: string) => request<T>(connection, path),
    post: <T,>(path: string, body?: unknown) =>
      request<T>(connection, path, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body ?? {}),
      }),
    put: <T,>(path: string, body: unknown) =>
      request<T>(connection, path, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      }),
    upload: <T,>(path: string, form: FormData) => request<T>(connection, path, { method: 'POST', body: form }),
  };
}
