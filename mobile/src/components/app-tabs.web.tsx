import { TabList, TabSlot, TabTrigger, Tabs, type TabListProps, type TabTriggerSlotProps } from 'expo-router/ui';
import { Pressable, StyleSheet, Text, View, type PressableProps } from 'react-native';

import { Colors, MaxContentWidth, Spacing } from '@/constants/theme';

/** The browser preview of the app (development only): the same four areas in a bar at the bottom. */
export default function AppTabs() {
  return (
    <Tabs>
      <TabSlot style={{ height: '100%' }} />
      <TabList asChild>
        <Bar>
          <TabTrigger name="index" href="/" asChild><TabButton>오늘</TabButton></TabTrigger>
          <TabTrigger name="looks" href="/looks" asChild><TabButton>코디</TabButton></TabTrigger>
          <TabTrigger name="closet" href="/closet" asChild><TabButton>옷장</TabButton></TabTrigger>
          <TabTrigger name="settings" href="/settings" asChild><TabButton>설정</TabButton></TabTrigger>
        </Bar>
      </TabList>
    </Tabs>
  );
}

function TabButton({ children, isFocused, ...props }: TabTriggerSlotProps) {
  return (
    <Pressable {...(props as PressableProps)} style={[styles.tab, isFocused && styles.focused]}>
      <Text style={[styles.label, isFocused && styles.focusedLabel]}>{children}</Text>
    </Pressable>
  );
}

function Bar(props: TabListProps) {
  return (
    <View {...props} style={styles.bar}>
      <View style={styles.inner}>{props.children}</View>
    </View>
  );
}

const styles = StyleSheet.create({
  bar: { position: 'absolute', bottom: 0, width: '100%', alignItems: 'center', padding: Spacing.two },
  inner: {
    flexDirection: 'row',
    gap: Spacing.one,
    width: '100%',
    maxWidth: MaxContentWidth,
    padding: Spacing.one,
    borderRadius: 18,
    backgroundColor: Colors.surface,
    borderWidth: 1,
    borderColor: Colors.line,
  },
  tab: { flex: 1, minHeight: 46, alignItems: 'center', justifyContent: 'center', borderRadius: 14 },
  focused: { backgroundColor: Colors.background },
  label: { fontSize: 15, color: Colors.muted },
  focusedLabel: { color: Colors.text, fontWeight: '700' },
});
