import { NativeTabs } from 'expo-router/native-tabs';

import { Colors } from '@/constants/theme';

/** The four areas, all on one level: today, making looks, the closet, settings. */
export default function AppTabs() {
  return (
    <NativeTabs backgroundColor={Colors.surface} indicatorColor={Colors.background} labelStyle={{ selected: { color: Colors.text } }}>
      <NativeTabs.Trigger name="index">
        <NativeTabs.Trigger.Label>오늘</NativeTabs.Trigger.Label>
        <NativeTabs.Trigger.Icon sf="sun.max" md="wb_sunny" />
      </NativeTabs.Trigger>
      <NativeTabs.Trigger name="looks">
        <NativeTabs.Trigger.Label>코디</NativeTabs.Trigger.Label>
        <NativeTabs.Trigger.Icon sf="sparkles" md="auto_awesome" />
      </NativeTabs.Trigger>
      <NativeTabs.Trigger name="closet">
        <NativeTabs.Trigger.Label>옷장</NativeTabs.Trigger.Label>
        <NativeTabs.Trigger.Icon sf="tshirt" md="checkroom" />
      </NativeTabs.Trigger>
      <NativeTabs.Trigger name="settings">
        <NativeTabs.Trigger.Label>설정</NativeTabs.Trigger.Label>
        <NativeTabs.Trigger.Icon sf="gearshape" md="settings" />
      </NativeTabs.Trigger>
    </NativeTabs>
  );
}
