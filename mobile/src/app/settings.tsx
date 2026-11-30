import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { Platform, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';

import { Body, Button, Card, H2, Muted, Notice, Screen } from '@/components/ui';
import { Colors, Spacing } from '@/constants/theme';
import { ApiError, errorText, useApi, type StylePrefs } from '@/lib/api';
import { readDevicePlace, savePlace, type WeatherPlace } from '@/lib/location';
import { DEFAULT_TIMES, remindersOn, reschedule, turnOffReminders, turnOnReminders, type ReminderTimes } from '@/lib/notifications';
import { readReminderTimes, saveReminderTimes } from '@/lib/prefs';
import { useServer } from '@/lib/server';

const time = (t: { hour: number; minute: number }) => `${t.hour}:${String(t.minute).padStart(2, '0')}`;
const limits = { morning: [4 * 60, 11 * 60 + 45], midday: [11 * 60, 18 * 60] } as const;

function TimeRow({ label, value, min, max, disabled, onChange }: {
  label: string;
  value: { hour: number; minute: number };
  min: number;
  max: number;
  disabled: boolean;
  onChange: (step: number) => void;
}) {
  const minutes = value.hour * 60 + value.minute;
  return (
    <View style={styles.row}>
      <Body style={styles.label}>{label}</Body>
      <Pressable accessibilityRole="button" accessibilityLabel={`${label} 15분 앞당기기`}
        accessibilityState={{ disabled: disabled || minutes <= min }} disabled={disabled || minutes <= min}
        onPress={() => onChange(-15)} style={styles.step}><Text style={styles.stepText}>−</Text></Pressable>
      <Body style={styles.time}>{time(value)}</Body>
      <Pressable accessibilityRole="button" accessibilityLabel={`${label} 15분 늦추기`}
        accessibilityState={{ disabled: disabled || minutes >= max }} disabled={disabled || minutes >= max}
        onPress={() => onChange(15)} style={styles.step}><Text style={styles.stepText}>+</Text></Pressable>
    </View>
  );
}

/** The server this phone talks to, and the two daily reminders. */
export default function SettingsScreen() {
  const { connection, disconnect } = useServer();
  const [on, setOn] = useState(false);
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [times, setTimes] = useState<ReminderTimes>(DEFAULT_TIMES);
  const [note, setNote] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([readReminderTimes(), remindersOn()]).then(([saved, enabled]) => {
      setTimes(saved);
      setOn(enabled);
    }).catch(() => setNote('알림 상태를 읽지 못했어요. 다시 열어 주세요.'))
      .finally(() => setLoading(false));
  }, []);

  async function toggle() {
    setBusy(true);
    setNote(null);
    try {
      if (on) {
        await turnOffReminders();
        setOn(false);
      } else {
        const result = await turnOnReminders(times);
        setOn(result === 'ON');
        if (result === 'DENIED') setNote('알림이 꺼져 있어요. 휴대폰 설정에서 이 앱의 알림을 허용해 주세요.');
      }
    } catch {
      setNote('알림을 바꾸지 못했어요. 다시 시도해 주세요.');
    } finally {
      setBusy(false);
    }
  }

  async function changeTime(which: keyof ReminderTimes, step: number) {
    const current = times[which].hour * 60 + times[which].minute;
    const nextMinutes = current + step;
    const [min, max] = limits[which];
    if (nextMinutes < min || nextMinutes > max) return;
    const next = { ...times, [which]: { hour: Math.floor(nextMinutes / 60), minute: nextMinutes % 60 } };
    setTimes(next);
    setBusy(true);
    setNote(null);
    try {
      await saveReminderTimes(next);
    } catch {
      setTimes(times);
      setNote('시각을 저장하지 못했어요. 다시 시도해 주세요.');
      setBusy(false);
      return;
    }
    try {
      if (on) await reschedule(next);
    } catch {
      setNote('시각은 저장했지만 알림을 다시 예약하지 못했어요. 다시 시도해 주세요.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <Screen title="설정">
      <H2>알림</H2>
      <Card>
        <TimeRow label="아침" value={times.morning} min={limits.morning[0]} max={limits.morning[1]}
          disabled={loading || busy} onChange={(step) => changeTime('morning', step)} />
        <TimeRow label="낮" value={times.midday} min={limits.midday[0]} max={limits.midday[1]}
          disabled={loading || busy} onChange={(step) => changeTime('midday', step)} />
        <Muted>아침 코디는 서버가 7시부터 만들어요. 그보다 이르게 알림을 맞추면 앱에서 [지금 만들기]를 눌러야 해요.</Muted>
        <Muted>휴대폰이 스스로 울리는 알림이에요. 알림은 준비됐다는 것만 알리고, 코디는 앱을 열 때 서버에서 받아 와요.</Muted>
        {Platform.OS === 'web'
          ? <Muted>브라우저 미리보기에서는 알림을 쓸 수 없어요.</Muted>
          : <Button label={on ? '알림 끄기' : '알림 켜기'} kind={on ? 'secondary' : 'primary'} onPress={toggle} busy={busy} disabled={loading} />}
        {note && <Notice>{note}</Notice>}
      </Card>
      {connection && <WeatherPlaceCard />}
      {connection && <ColdCard />}
      <H2>서버</H2>
      <Card>
        <Body>{connection?.url}</Body>
        <Muted>다른 서버에 연결하거나 비밀번호가 바뀌었으면 연결을 끊고 다시 연결해요.</Muted>
        <Button label="연결 끊기" kind="secondary" onPress={disconnect} />
      </Card>
    </Screen>
  );
}

const SOURCE_KO: Record<string, string> = { CITY: '도시로 정함', DEVICE: '휴대폰 위치', DEFAULT: '기본값 서울' };

/** Where the closet weather is read for: a city picked from a search, or the phone's coarse place (CL-10). */
function WeatherPlaceCard() {
  const api = useApi();
  const client = useQueryClient();
  const place = useQuery({ queryKey: ['closet', 'place'], queryFn: () => api.get<WeatherPlace>('/closet/place') });
  const [query, setQuery] = useState('');
  const [note, setNote] = useState<string | null>(null);
  const search = useMutation({
    mutationFn: (q: string) => api.get<WeatherPlace[]>(`/closet/places?q=${encodeURIComponent(q)}`),
  });
  const save = useMutation({
    mutationFn: async (choice: { kind: 'CITY'; place: WeatherPlace } | { kind: 'DEVICE' }) => {
      if (choice.kind === 'CITY') {
        const { name, latitude, longitude } = choice.place;
        return savePlace(api.connection, { name: name!, latitude: latitude!, longitude: longitude!, source: 'CITY' });
      }
      const read = await readDevicePlace();
      if (read.status === 'DENIED') return 'DENIED' as const;
      return savePlace(api.connection, { ...read.place, source: 'DEVICE' });
    },
    onSuccess: (saved) => {
      if (saved === 'DENIED') {
        setNote('위치 권한이 없어요. 도시를 골라 주세요.');
        return;
      }
      client.setQueryData(['closet', 'place'], saved);
      client.invalidateQueries({ queryKey: ['closet', 'weather'] });
      search.reset();
      setQuery('');
    },
    onError: (error) => setNote(error instanceof ApiError ? errorText(error) : '위치를 읽지 못했어요. 도시를 골라 주세요.'),
  });
  const q = query.trim();
  const find = () => {
    setNote(null);
    if (q) search.mutate(q);
  };

  return (
    <>
      <H2>날씨 위치</H2>
      <Card>
        {place.data && <Body>{place.data.name} · {SOURCE_KO[place.data.source ?? ''] ?? place.data.source}</Body>}
        {place.error && <Notice tone="error">{errorText(place.error)}</Notice>}
        <TextInput style={styles.input} value={query} onChangeText={setQuery} maxLength={60} placeholder="도시 이름 (예: 부산)"
          placeholderTextColor={Colors.muted} returnKeyType="search" onSubmitEditing={find} accessibilityLabel="도시 검색" />
        <Button label="도시 찾기" kind="secondary" onPress={find} busy={search.isPending} disabled={!q || save.isPending} />
        {search.error && <Notice tone="error">{errorText(search.error)}</Notice>}
        {search.data?.length === 0 && <Muted>찾는 도시가 없어요. 다른 이름으로 찾아 주세요.</Muted>}
        {(search.data ?? []).map((city, index) => (
          <Pressable key={`${city.name}-${index}`} accessibilityRole="button" accessibilityLabel={`${city.name}로 정하기`}
            disabled={save.isPending} onPress={() => { setNote(null); save.mutate({ kind: 'CITY', place: city }); }}
            style={styles.city}>
            <Body>{city.name}</Body>
          </Pressable>
        ))}
        {/* a browser preview has no phone location to offer */}
        {Platform.OS !== 'web' && (
          <Button label="휴대폰 위치 쓰기" onPress={() => { setNote(null); save.mutate({ kind: 'DEVICE' }); }}
            busy={save.isPending} />
        )}
        <Muted>휴대폰 위치는 약 10km 단위로만 서버에 보내요. 앱을 열 때만 읽어요.</Muted>
        {note && <Notice>{note}</Notice>}
      </Card>
    </>
  );
}

const SENSITIVITY: { value: 'COLD' | 'NORMAL' | 'HEAT'; label: string }[] = [
  { value: 'COLD', label: '추위를 잘 타요' },
  { value: 'NORMAL', label: '보통' },
  { value: 'HEAT', label: '더위를 잘 타요' },
];

/** How the cold feels to the user (SR-11): the server reads the day 3 °C colder or warmer for the looks. */
function ColdCard() {
  const api = useApi();
  const client = useQueryClient();
  const prefs = useQuery({ queryKey: ['closet', 'prefs'], queryFn: () => api.get<StylePrefs>('/closet/prefs') });
  const save = useMutation({
    mutationFn: (next: { coldSensitivity: string; thermalUnderwear: boolean }) => api.put<StylePrefs>('/closet/prefs', next),
    onSuccess: (saved) => client.setQueryData(['closet', 'prefs'], saved),
  });
  const current = prefs.data;
  // the whole card is sent each time: the server asks for both fields
  const change = (patch: Partial<{ coldSensitivity: string; thermalUnderwear: boolean }>) => {
    if (!current) return;
    save.mutate({ coldSensitivity: current.coldSensitivity ?? 'NORMAL', thermalUnderwear: current.thermalUnderwear ?? false, ...patch });
  };
  const disabled = !current || save.isPending;

  return (
    <>
      <H2>추위</H2>
      <Card>
        <View style={styles.choices}>
          {SENSITIVITY.map((s) => {
            const selected = current?.coldSensitivity === s.value;
            return (
              <Pressable key={s.value} accessibilityRole="radio" accessibilityState={{ selected, disabled }}
                disabled={disabled} onPress={() => change({ coldSensitivity: s.value })}
                style={[styles.choice, selected && styles.choiceOn]}>
                <Text style={[styles.choiceText, selected && styles.choiceTextOn]}>{s.label}</Text>
              </Pressable>
            );
          })}
        </View>
        <Pressable accessibilityRole="switch" accessibilityState={{ checked: !!current?.thermalUnderwear, disabled }}
          disabled={disabled} onPress={() => change({ thermalUnderwear: !current?.thermalUnderwear })}
          style={[styles.choice, current?.thermalUnderwear && styles.choiceOn]}>
          <Text style={[styles.choiceText, current?.thermalUnderwear && styles.choiceTextOn]}>
            {current?.thermalUnderwear ? '✓ ' : ''}내복·발열 내의를 입어요
          </Text>
        </Pressable>
        <Muted>추위를 잘 타면 3 °C 더 춥게, 더위를 잘 타면 3 °C 덜 춥게 보고 코디를 골라요. 내복은 한겨울에만 따져요.</Muted>
        {prefs.error && <Notice tone="error">{errorText(prefs.error)}</Notice>}
        {save.error && <Notice tone="error">{errorText(save.error)}</Notice>}
      </Card>
    </>
  );
}

const styles = StyleSheet.create({
  choices: { flexDirection: 'row', flexWrap: 'wrap', gap: Spacing.two },
  choice: { minHeight: 44, paddingHorizontal: 14, borderWidth: 1, borderColor: Colors.line, borderRadius: 22, alignItems: 'center', justifyContent: 'center' },
  choiceOn: { backgroundColor: Colors.text, borderColor: Colors.text },
  choiceText: { fontSize: 15, color: Colors.text },
  choiceTextOn: { color: Colors.background },
  input: { minHeight: 50, borderWidth: 1, borderColor: Colors.line, borderRadius: 12, paddingHorizontal: 14, fontSize: 16, color: Colors.text, backgroundColor: Colors.background },
  city: { minHeight: 44, justifyContent: 'center', borderBottomWidth: 1, borderColor: Colors.line },
  row: { flexDirection: 'row', alignItems: 'center', gap: Spacing.two },
  label: { flex: 1 },
  step: { width: 44, height: 44, borderWidth: 1, borderColor: Colors.line, borderRadius: 10, alignItems: 'center', justifyContent: 'center' },
  stepText: { fontSize: 24, color: Colors.text },
  time: { width: 48, textAlign: 'center' },
});
