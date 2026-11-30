import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import * as Linking from 'expo-linking';
import { useEffect, useRef } from 'react';
import { Platform, RefreshControl, Text, View } from 'react-native';

import type { components } from '@/api/schema';
import { ItemTile, LookCard } from '@/components/look-card';
import { Colors } from '@/constants/theme';
import { Body, Button, Card, H2, Loading, Muted, Notice, Screen } from '@/components/ui';
import { errorText, useApi, type ClosetSet } from '@/lib/api';
import { readDevicePlace, savePlace, type WeatherPlace } from '@/lib/location';
import { useDaily, useGarments, useLookActions } from '@/lib/queries';

/**
 * Today: the outfit made this morning from owned clothes only (one pick and two alternatives), then the day's
 * "worth buying" once it exists (after midday).
 */
export default function TodayScreen() {
  const api = useApi();
  const client = useQueryClient();
  const garments = useGarments();
  const today = useDaily('today');
  const pick = useDaily('pick');
  // the forecast changes slowly and the server keeps it for the day: once an hour is plenty
  const weather = useQuery({
    queryKey: ['closet', 'weather'],
    queryFn: () => api.get<Weather>('/closet/weather'),
    staleTime: 60 * 60 * 1000,
  });
  useDevicePlaceRefresh();
  const actions = useLookActions();
  const make = useMutation({
    mutationFn: () => api.post<ClosetSet>('/closet/today'),
    onSuccess: (value) => client.setQueryData(['closet', 'today'], value),
  });
  const refreshing = today.isRefetching || pick.isRefetching;
  const refresh = () => {
    today.refetch();
    pick.refetch();
    garments.refetch();
    weather.refetch();
  };
  const set = today.data;
  const error = today.error ?? make.error ?? actions.rate.error ?? actions.worn.error;

  return (
    <Screen title="오늘 입을 옷" refresh={<RefreshControl refreshing={refreshing} onRefresh={refresh} />}>
      {!!weather.data?.summary && <WeatherLine weather={weather.data} />}
      {today.isPending && <Loading />}
      {error && <Notice tone="error">{errorText(error)}</Notice>}

      {!today.isPending && !today.error && !set && (
        <Card>
          <Body>오늘 코디가 아직 없어요.</Body>
          <Muted>매일 아침 7시에 가진 옷으로 만들어 둬요. 지금 바로 만들 수도 있어요.</Muted>
          <Button label="지금 만들기" onPress={() => make.mutate()} busy={make.isPending} />
        </Card>
      )}
      {set?.status === 'SUGGESTING' && <Notice>오늘 코디를 고르는 중이에요. 1~2분 걸려요.</Notice>}
      {set?.status === 'FAILED' && (
        <Card>
          <Body>오늘 코디를 만들지 못했어요.</Body>
          {!!set.failure && <Muted>{set.failure}</Muted>}
          <Button label="다시 만들기" onPress={() => make.mutate()} busy={make.isPending} />
        </Card>
      )}
      {set?.status === 'READY' && (
        <>
          {!!set.notice && <Notice>{set.notice}</Notice>}
          {(set.looks ?? []).map((look, index) => (
            <LookSection key={look.position} heading={index === 0 ? null : index === 1 ? '다른 안' : null}>
              <LookCard
                look={look}
                garments={garments.byId}
                connection={api.connection}
                worn={set.wornPosition === look.position}
                busy={actions.rate.isPending || actions.worn.isPending}
                onWorn={() => actions.worn.mutate({ setId: set.id!, position: look.position! })}
                onRate={(rating) => actions.rate.mutate({ setId: set.id!, position: look.position!, rating })}
              />
            </LookSection>
          ))}
        </>
      )}

      {pick.data?.status === 'READY' && (
        <>
          <H2>오늘 살 만한 것</H2>
          {(pick.data.picks ?? []).slice(0, 1).map((p, index) => (
            <Card key={index} style={{ flexDirection: 'row', alignItems: 'center' }}>
              <ItemTile item={p.item!} garment={garments.byId.get(p.item?.garmentId ?? '')} connection={api.connection} />
              <Body style={{ flex: 1 }}>이게 있으면 코디 {p.looks?.length ?? 0}개가 새로 생겨요.</Body>
            </Card>
          ))}
          {(pick.data.looks ?? []).map((look) => (
            <LookCard
              key={look.position}
              look={look}
              garments={garments.byId}
              connection={api.connection}
              busy={actions.rate.isPending}
              onRate={(rating) => actions.rate.mutate({ setId: pick.data!.id!, position: look.position!, rating })}
            />
          ))}
        </>
      )}
    </Screen>
  );
}

type Weather = components['schemas']['WeatherView'];

/**
 * When the weather follows the phone, its place is read once each time this screen opens and saved only if it moved
 * (by the rounded value). No prompt, no background reads; any failure is silent and the old place stays.
 */
function useDevicePlaceRefresh() {
  const api = useApi();
  const client = useQueryClient();
  const checked = useRef(false);
  const place = useQuery({ queryKey: ['closet', 'place'], queryFn: () => api.get<WeatherPlace>('/closet/place') });
  const saved = place.data;
  useEffect(() => {
    if (checked.current || Platform.OS === 'web' || saved?.source !== 'DEVICE') return;
    checked.current = true;
    (async () => {
      const read = await readDevicePlace({ ask: false });
      if (read.status !== 'OK') return;
      if (read.place.latitude === saved.latitude && read.place.longitude === saved.longitude) return;
      const next = await savePlace(api.connection, { ...read.place, source: 'DEVICE' });
      client.setQueryData(['closet', 'place'], next);
      await client.invalidateQueries({ queryKey: ['closet', 'weather'] });
    })().catch(() => undefined);
  }, [saved, api.connection, client]);
}

/** Open-Meteo's licence (CC BY 4.0) asks for the credit right next to the data. */
function WeatherLine({ weather }: { weather: Weather }) {
  return (
    <View style={{ flexDirection: 'row', flexWrap: 'wrap', alignItems: 'baseline', columnGap: 8 }}>
      <Muted>{weather.place ? `${weather.place} · ${weather.summary}` : weather.summary}</Muted>
      {!!weather.attributionUrl && (
        <Text
          accessibilityRole="link"
          onPress={() => Linking.openURL(weather.attributionUrl!)}
          style={{ fontSize: 11, color: Colors.muted, textDecorationLine: 'underline' }}>
          {weather.attribution}
        </Text>
      )}
    </View>
  );
}

function LookSection({ heading, children }: { heading: string | null; children: React.ReactNode }) {
  return (
    <>
      {heading && <H2>{heading}</H2>}
      {children}
    </>
  );
}
