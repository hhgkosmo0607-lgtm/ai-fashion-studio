import { type ReactNode } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, View, type TextProps, type ViewProps } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { Colors, MaxContentWidth, Radius, Spacing } from '@/constants/theme';

/** A page: title on top, content scrolls, kept to a readable width on tablets and in the browser. */
export function Screen({ title, children, refresh }: { title: string; children: ReactNode; refresh?: ReactNode }) {
  return (
    <SafeAreaView style={styles.safe} edges={['top']}>
      <ScrollView contentContainerStyle={styles.scroll} refreshControl={refresh as never}>
        <View style={styles.page}>
          <Text style={styles.title}>{title}</Text>
          {children}
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

export function Card({ style, ...rest }: ViewProps) {
  return <View style={[styles.card, style]} {...rest} />;
}

export function H2(props: TextProps) {
  return <Text {...props} style={[styles.h2, props.style]} />;
}

export function Body(props: TextProps) {
  return <Text {...props} style={[styles.body, props.style]} />;
}

export function Muted(props: TextProps) {
  return <Text {...props} style={[styles.muted, props.style]} />;
}

export function Notice({ children, tone = 'notice' }: { children: ReactNode; tone?: 'notice' | 'error' }) {
  return (
    <View style={[styles.notice, tone === 'error' && styles.errorBox]}>
      <Text style={[styles.noticeText, tone === 'error' && styles.errorText]}>{children}</Text>
    </View>
  );
}

export function Button({ label, onPress, kind = 'primary', disabled, busy }: {
  label: string;
  onPress: () => void;
  kind?: 'primary' | 'secondary';
  disabled?: boolean;
  busy?: boolean;
}) {
  const off = disabled || busy;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ disabled: !!off }}
      disabled={off}
      onPress={onPress}
      style={({ pressed }) => [styles.button, kind === 'secondary' && styles.secondary, off && styles.off, pressed && styles.pressed]}>
      {busy && <ActivityIndicator color={kind === 'primary' ? Colors.accentText : Colors.text} />}
      <Text style={[styles.buttonText, kind === 'secondary' && styles.secondaryText]}>{label}</Text>
    </Pressable>
  );
}

export function Loading() {
  return <ActivityIndicator style={{ marginVertical: Spacing.five }} color={Colors.accent} />;
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: Colors.background },
  scroll: { alignItems: 'center', paddingBottom: 120 },
  page: { width: '100%', maxWidth: MaxContentWidth, paddingHorizontal: Spacing.three, gap: Spacing.three },
  title: { fontSize: 30, fontWeight: '700', color: Colors.text, marginTop: Spacing.three },
  card: {
    backgroundColor: Colors.surface,
    borderRadius: Radius,
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: Colors.line,
    padding: Spacing.three,
    gap: Spacing.two,
  },
  h2: { fontSize: 18, fontWeight: '700', color: Colors.text },
  body: { fontSize: 16, lineHeight: 24, color: Colors.text },
  muted: { fontSize: 14, lineHeight: 20, color: Colors.muted },
  notice: { backgroundColor: Colors.notice, borderRadius: 10, padding: Spacing.three },
  noticeText: { fontSize: 15, lineHeight: 22, color: Colors.noticeText },
  errorBox: { backgroundColor: '#FBECEA' },
  errorText: { color: Colors.danger },
  button: {
    minHeight: 50,
    borderRadius: 12,
    paddingHorizontal: Spacing.three,
    backgroundColor: Colors.accent,
    flexDirection: 'row',
    gap: Spacing.two,
    alignItems: 'center',
    justifyContent: 'center',
  },
  secondary: { backgroundColor: 'transparent', borderWidth: 1, borderColor: Colors.line },
  buttonText: { fontSize: 16, fontWeight: '700', color: Colors.accentText },
  secondaryText: { color: Colors.text },
  off: { opacity: 0.45 },
  pressed: { opacity: 0.75 },
});
