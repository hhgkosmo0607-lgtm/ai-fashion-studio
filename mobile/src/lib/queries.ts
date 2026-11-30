import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useMemo } from 'react';

import { useApi, type ClosetSet, type Garment } from '@/lib/api';

/** Every garment by id, so a look can show each garment's own photo. */
export function useGarments() {
  const api = useApi();
  const query = useQuery({ queryKey: ['garments'], queryFn: () => api.get<Garment[]>('/garments') });
  const byId = useMemo(() => new Map((query.data ?? []).map((g) => [g.id ?? '', g])), [query.data]);
  return { ...query, byId };
}

/** While the AI is still working the set is asked for again every few seconds. */
const whileSuggesting = (query: { state: { data?: ClosetSet | null } }) => (query.state.data?.status === 'SUGGESTING' ? 4000 : false);

export function useDaily(kind: 'today' | 'pick') {
  const api = useApi();
  return useQuery({ queryKey: ['closet', kind], queryFn: () => api.get<ClosetSet>(`/closet/${kind}`), refetchInterval: whileSuggesting });
}

export function useSet(id: string | undefined) {
  const api = useApi();
  return useQuery({ queryKey: ['closet', 'set', id], enabled: !!id, queryFn: () => api.get<ClosetSet>(`/closet/sets/${id}`), refetchInterval: whileSuggesting });
}

export function useRecentSets() {
  const api = useApi();
  return useQuery({ queryKey: ['closet', 'sets'], queryFn: () => api.get<ClosetSet[]>('/closet/sets?limit=10') });
}

/** Rating a look or marking it worn returns the whole set; every list that shows it is refreshed. */
export function useLookActions() {
  const api = useApi();
  const client = useQueryClient();
  const done = () => client.invalidateQueries({ queryKey: ['closet'] });
  const rate = useMutation({
    mutationFn: (v: { setId: string; position: number; rating: 'LIKE' | 'DISLIKE' }) =>
      api.post<ClosetSet>(`/closet/sets/${v.setId}/looks/${v.position}/rating`, { rating: v.rating }),
    onSuccess: done,
  });
  const worn = useMutation({
    mutationFn: (v: { setId: string; position: number }) => api.post<ClosetSet>(`/closet/sets/${v.setId}/looks/${v.position}/worn`),
    onSuccess: done,
  });
  return { rate, worn };
}
