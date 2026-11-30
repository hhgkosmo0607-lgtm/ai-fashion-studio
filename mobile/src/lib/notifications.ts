import * as Notifications from 'expo-notifications';
import { AndroidImportance } from 'expo-notifications';
import { Platform } from 'react-native';

/**
 * Two reminders a day made by the phone itself (no push server): the morning look and the midday pick. The server
 * makes both ahead of time; the reminder only says "it is ready" and the app fetches it when opened.
 */
export const DEFAULT_TIMES = { morning: { hour: 7, minute: 0 }, midday: { hour: 12, minute: 0 } } as const;
export type ReminderTimes = { morning: { hour: number; minute: number }; midday: { hour: number; minute: number } };

export type ReminderResult = 'ON' | 'DENIED' | 'UNSUPPORTED';

export async function turnOnReminders(times: ReminderTimes): Promise<ReminderResult> {
  if (Platform.OS === 'web') return 'UNSUPPORTED';
  const current = await Notifications.getPermissionsAsync();
  const granted = current.granted || (await Notifications.requestPermissionsAsync()).granted;
  if (!granted) return 'DENIED';
  if (Platform.OS === 'android') {
    await Notifications.setNotificationChannelAsync('daily', {
      name: '오늘 코디와 살 만한 것',
      importance: AndroidImportance.DEFAULT,
    });
  }
  await scheduleReminders(times);
  return 'ON';
}

export async function reschedule(times: ReminderTimes): Promise<void> {
  if (await remindersOn()) await scheduleReminders(times);
}

async function scheduleReminders(times: ReminderTimes) {
  await Notifications.cancelAllScheduledNotificationsAsync();
  await schedule('오늘 입을 옷이 준비됐어요', '가진 옷으로 고른 오늘 코디를 확인해 보세요.', times.morning);
  await schedule('오늘 살 만한 것', '이게 있으면 새로 생기는 코디를 보여 드려요.', times.midday);
}

export async function turnOffReminders() {
  if (Platform.OS !== 'web') await Notifications.cancelAllScheduledNotificationsAsync();
}

export async function remindersOn(): Promise<boolean> {
  if (Platform.OS === 'web') return false;
  return (await Notifications.getAllScheduledNotificationsAsync()).length > 0;
}

function schedule(title: string, body: string, time: { hour: number; minute: number }) {
  return Notifications.scheduleNotificationAsync({
    content: { title, body },
    trigger: { type: Notifications.SchedulableTriggerInputTypes.DAILY, channelId: 'daily', ...time },
  });
}

/** Show the reminder also while the app is open. */
export function showRemindersInForeground() {
  if (Platform.OS === 'web') return;
  Notifications.setNotificationHandler({
    handleNotification: async () => ({
      shouldShowBanner: true,
      shouldShowList: true,
      shouldPlaySound: false,
      shouldSetBadge: false,
    }),
  });
}
