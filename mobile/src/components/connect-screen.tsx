import { useState } from 'react';
import { StyleSheet, TextInput } from 'react-native';

import { Button, Card, Muted, Notice, Screen } from '@/components/ui';
import { Colors } from '@/constants/theme';
import { ConnectError, useServer } from '@/lib/server';

const REASON_KO: Record<ConnectError['reason'], string> = {
  UNREACHABLE: '그 주소에 연결할 수 없어요. 서버가 켜져 있는지, 휴대폰이 같은 네트워크에 있는지 확인해 주세요.',
  WRONG_PASSWORD: '비밀번호가 달라요.',
  PAUSED: '비밀번호를 여러 번 틀려서 로그인이 5분 동안 멈췄어요. 잠시 뒤에 다시 해 주세요.',
  NOT_THIS_APP: '그 주소는 이 앱의 서버가 아니에요. 주소를 다시 확인해 주세요.',
};

/** First run, and whenever the session ended: where the server is and its password. */
export function ConnectScreen({ initialUrl = '' }: { initialUrl?: string }) {
  const { connect } = useServer();
  const [url, setUrl] = useState(initialUrl);
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  async function submit() {
    setBusy(true);
    setProblem(null);
    try {
      await connect(url, password);
    } catch (error) {
      setProblem(error instanceof ConnectError ? REASON_KO[error.reason] : '연결하지 못했어요.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <Screen title="서버 연결">
      <Card>
        <Muted>서버 주소</Muted>
        <TextInput
          style={styles.input}
          value={url}
          onChangeText={setUrl}
          placeholder="예: https://내맥.tailnet.ts.net"
          placeholderTextColor={Colors.muted}
          autoCapitalize="none"
          autoCorrect={false}
          keyboardType="url"
          accessibilityLabel="서버 주소"
        />
        <Muted>앱 비밀번호 (서버에 비밀번호가 없으면 비워 두세요)</Muted>
        <TextInput
          style={styles.input}
          value={password}
          onChangeText={setPassword}
          secureTextEntry
          autoCapitalize="none"
          accessibilityLabel="앱 비밀번호"
          onSubmitEditing={submit}
        />
        {problem && <Notice tone="error">{problem}</Notice>}
        <Button label="연결" onPress={submit} busy={busy} disabled={!url.trim()} />
      </Card>
      <Muted>주소와 로그인 정보는 이 휴대폰 안에만 보관해요. 비밀번호 자체는 보관하지 않아요.</Muted>
    </Screen>
  );
}

const styles = StyleSheet.create({
  input: {
    minHeight: 50,
    borderWidth: 1,
    borderColor: Colors.line,
    borderRadius: 12,
    paddingHorizontal: 14,
    fontSize: 16,
    color: Colors.text,
    backgroundColor: Colors.background,
  },
});
