import * as SecureStore from 'expo-secure-store';
import { Platform } from 'react-native';

import { DEFAULT_TIMES, type ReminderTimes } from '@/lib/notifications';

const KEY = 'closet.reminders';

function validTime(value: unknown): value is { hour: number; minute: number } {
  if (typeof value !== 'object' || value === null) return false;
  const { hour, minute } = value as Record<string, unknown>;
  return Number.isInteger(hour) && Number(hour) >= 0 && Number(hour) <= 23
    && (minute === 0 || minute === 15 || minute === 30 || minute === 45);
}

export async function readReminderTimes(): Promise<ReminderTimes> {
  try {
    const raw = Platform.OS === 'web' ? globalThis.localStorage?.getItem(KEY) : await SecureStore.getItemAsync(KEY);
    if (!raw) return DEFAULT_TIMES;
    const saved: unknown = JSON.parse(raw);
    if (typeof saved !== 'object' || saved === null) return DEFAULT_TIMES;
    const { morning, midday } = saved as Record<string, unknown>;
    return {
      morning: validTime(morning) ? morning : DEFAULT_TIMES.morning,
      midday: validTime(midday) ? midday : DEFAULT_TIMES.midday,
    };
  } catch {
    return DEFAULT_TIMES;
  }
}

export async function saveReminderTimes(times: ReminderTimes): Promise<void> {
  const raw = JSON.stringify(times);
  if (Platform.OS === 'web') globalThis.localStorage?.setItem(KEY, raw);
  else await SecureStore.setItemAsync(KEY, raw);
}
