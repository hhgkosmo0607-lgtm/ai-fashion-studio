import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Image } from 'expo-image';
import * as ImagePicker from 'expo-image-picker';
import { useState } from 'react';
import { Alert, Platform, Pressable, RefreshControl, StyleSheet, Text, View } from 'react-native';

import { GarmentEditor } from '@/components/garment-editor';
import { Body, Button, Card, H2, Loading, Muted, Notice, Screen } from '@/components/ui';
import { Colors, Spacing } from '@/constants/theme';
import { ApiError, errorText, imageSource, request, useApi, type Analysis, type Garment } from '@/lib/api';
import { useGarments } from '@/lib/queries';

type Ownership = 'OWNED' | 'WISHLIST';
const CATEGORY_KO: Record<string, string> = { OUTER: '겉옷', TOP: '상의', BOTTOM: '하의', DRESS: '원피스', SHOES: '신발', BAG: '가방', ACCESSORY: '액세서리' };

/**
 * The closet: clothes I own and clothes I want. A photo is added from the library or the camera; the server reads it
 * (category, color, material) and the garment counts only after that reading is confirmed here.
 */
export default function ClosetScreen() {
  const api = useApi();
  const client = useQueryClient();
  const garments = useGarments();
  const [tab, setTab] = useState<Ownership>('OWNED');
  const [note, setNote] = useState<string | null>(null);
  const [openId, setOpenId] = useState<string | null>(null);

  const upload = useMutation({
    mutationFn: async (asset: ImagePicker.ImagePickerAsset) => {
      const form = new FormData();
      // the browser gives a File; a phone gives a local address that React Native reads when sending the form
      if (Platform.OS === 'web' && asset.file) form.append('file', asset.file);
      else form.append('file', { uri: asset.uri, name: asset.fileName ?? 'garment.jpg', type: asset.mimeType ?? 'image/jpeg' } as unknown as Blob);
      return api.upload<{ garment?: Garment; duplicate?: boolean }>(`/garments?ownership=${tab}`, form);
    },
    onSuccess: (result) => {
      setNote(result?.duplicate ? '이미 옷장에 있는 사진이에요.' : '올렸어요. AI가 옷을 읽는 중이에요 (1분쯤).');
      client.invalidateQueries({ queryKey: ['garments'] });
    },
  });

  async function pick(from: 'library' | 'camera') {
    setNote(null);
    if (from === 'camera') {
      const permission = await ImagePicker.requestCameraPermissionsAsync();
      if (!permission.granted) {
        setNote('카메라를 쓸 수 없어요. 휴대폰 설정에서 이 앱의 카메라를 허용해 주세요.');
        return;
      }
    }
    const result = from === 'camera'
      ? await ImagePicker.launchCameraAsync({ mediaTypes: ['images'], quality: 0.9 })
      : await ImagePicker.launchImageLibraryAsync({ mediaTypes: ['images'], quality: 0.9 });
    if (!result.canceled && result.assets[0]) upload.mutate(result.assets[0]);
  }

  const all = (garments.data ?? []).filter((g) => g.status !== 'ARCHIVED');
  const waiting = all.filter((g) => g.status === 'DRAFT');
  const shown = all.filter((g) => g.status === 'ACTIVE' && g.ownership === tab);

  return (
    <Screen title="옷장" refresh={<RefreshControl refreshing={garments.isRefetching} onRefresh={() => { garments.refetch(); }} />}>
      <View style={styles.tabs} accessibilityRole="tablist">
        {(['OWNED', 'WISHLIST'] as const).map((value) => (
          <Pressable key={value} onPress={() => setTab(value)} style={[styles.tab, tab === value && styles.tabOn]} accessibilityRole="tab" accessibilityState={{ selected: tab === value }}>
            <Text style={[styles.tabText, tab === value && styles.tabTextOn]}>{value === 'OWNED' ? '내 옷' : '사고 싶은 옷'}</Text>
          </Pressable>
        ))}
      </View>
      <Card>
        <Muted>{tab === 'OWNED' ? '가진 옷을 넣어요. 옷 하나만 보이게 찍으면 잘 읽어요.' : '사고 싶은 옷의 사진이나 화면 캡처를 넣어요.'}</Muted>
        <View style={styles.addRow}>
          <View style={{ flex: 1 }}><Button label="사진에서 고르기" onPress={() => pick('library')} busy={upload.isPending} /></View>
          {Platform.OS !== 'web' && <View style={{ flex: 1 }}><Button label="찍기" kind="secondary" onPress={() => pick('camera')} disabled={upload.isPending} /></View>}
        </View>
        {note && <Notice>{note}</Notice>}
        {upload.error && <Notice tone="error">{errorText(upload.error)}</Notice>}
      </Card>

      {waiting.length > 0 && <H2>확인할 옷</H2>}
      {waiting.map((g) => <Review key={g.id} garment={g} />)}

      {garments.isPending && <Loading />}
      {garments.error && <Notice tone="error">{errorText(garments.error)}</Notice>}
      {!garments.isPending && shown.length === 0 && <Muted>{tab === 'OWNED' ? '아직 내 옷이 없어요.' : '아직 사고 싶은 옷이 없어요.'}</Muted>}
      <View style={styles.grid}>
        {shown.map((g) => (
          <Pressable key={g.id} onPress={() => setOpenId(openId === g.id ? null : g.id ?? null)}
            style={styles.cell} accessibilityRole="button" accessibilityState={{ expanded: openId === g.id }}
            accessibilityLabel={`${g.displayName} 자세히 보기`}>
            {g.primaryImageId
              ? <Image source={imageSource(api.connection, g.primaryImageId)} style={styles.photo} contentFit="cover" accessibilityLabel={g.displayName} />
              : <View style={styles.photo} />}
            <Text style={styles.name} numberOfLines={1}>{g.displayName}</Text>
            <Muted>{CATEGORY_KO[g.category ?? ''] ?? ''}</Muted>
          </Pressable>
        ))}
      </View>
      {shown.filter((g) => g.id === openId).map((g) => <GarmentDetail key={g.id} garment={g} onClose={() => setOpenId(null)} />)}
    </Screen>
  );
}

/** A garment whose reading is not confirmed yet: what the AI read, and "맞아요". */
function Review({ garment }: { garment: Garment }) {
  const api = useApi();
  const client = useQueryClient();
  const [editing, setEditing] = useState(false);
  const analysis = useQuery({
    queryKey: ['analysis', garment.id],
    queryFn: async () => {
      try {
        return await api.get<Analysis>(`/garments/${garment.id}/analysis`);
      } catch (error) {
        // no reading yet (just uploaded): keep asking
        if (error instanceof ApiError && error.status === 404) return null;
        throw error;
      }
    },
    refetchInterval: (query) => (!query.state.data || query.state.data.status === 'PENDING' ? 4000 : false),
  });
  const confirm = useMutation({
    mutationFn: () => api.post<Analysis>(`/analyses/${analysis.data!.id}/confirm`, { attributes: analysis.data!.attributes }),
    onSuccess: () => {
      client.invalidateQueries({ queryKey: ['garments'] });
      client.invalidateQueries({ queryKey: ['analysis', garment.id] });
    },
  });
  const again = useMutation({
    mutationFn: () => api.post<Analysis>(`/garments/${garment.id}/analysis`, { imageId: analysis.data?.sourceImageId ?? garment.primaryImageId }),
    onSuccess: () => analysis.refetch(),
  });
  const data = analysis.data;
  const attributes = data?.attributes;
  const colors = (attributes?.colors ?? []).map((c) => c.nameKo).filter(Boolean).join(', ');
  if (editing && data?.id && attributes) {
    return <GarmentEditor garment={garment} analysis={data} onCancel={() => setEditing(false)} onSaved={() => setEditing(false)} />;
  }
  return (
    <Card style={{ flexDirection: 'row', gap: Spacing.three }}>
      {garment.primaryImageId && <Image source={imageSource(api.connection, garment.primaryImageId)} style={styles.reviewPhoto} contentFit="cover" />}
      <View style={{ flex: 1, gap: Spacing.two }}>
        {(!data || data.status === 'PENDING') && <Muted>AI가 옷을 읽는 중이에요…</Muted>}
        {data?.status === 'FAILED' && (
          <>
            <Body>옷을 읽지 못했어요.</Body>
            <Button label="다시 읽기" kind="secondary" onPress={() => again.mutate()} busy={again.isPending} />
          </>
        )}
        {data?.status === 'DRAFT' && attributes && (
          <>
            <Body>{[CATEGORY_KO[attributes.category ?? ''], attributes.subtype].filter(Boolean).join(' · ')}</Body>
            <Muted>{[colors, attributes.material, attributes.pattern].filter(Boolean).join(' · ')}</Muted>
            <View style={styles.actions}>
              <View style={styles.action}><Button label="맞아요" onPress={() => confirm.mutate()} busy={confirm.isPending} /></View>
              <View style={styles.action}><Button label="고치기" kind="secondary" onPress={() => setEditing(true)} disabled={confirm.isPending} /></View>
            </View>
          </>
        )}
        {(confirm.error || again.error) && <Notice tone="error">{errorText(confirm.error ?? again.error)}</Notice>}
      </View>
    </Card>
  );
}

function GarmentDetail({ garment, onClose }: { garment: Garment; onClose: () => void }) {
  const api = useApi();
  const client = useQueryClient();
  const [editing, setEditing] = useState(false);
  const analysis = useQuery({
    queryKey: ['analysis', garment.id],
    queryFn: async () => {
      try {
        return await api.get<Analysis>(`/garments/${garment.id}/analysis`);
      } catch (error) {
        // an item kept from "살 만한 것" has no photo to read, so it has no analysis: nothing to fix there
        if (error instanceof ApiError && error.status === 404) return null;
        throw error;
      }
    },
  });
  const refresh = async () => {
    await Promise.all([
      client.invalidateQueries({ queryKey: ['garments'] }),
      client.invalidateQueries({ queryKey: ['analysis', garment.id] }),
    ]);
  };
  const move = useMutation({
    mutationFn: () => request<Garment>(api.connection, `/garments/${garment.id}`, {
      method: 'PATCH', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ownership: garment.ownership === 'OWNED' ? 'WISHLIST' : 'OWNED' }),
    }),
    onSuccess: async () => { await refresh(); onClose(); },
  });
  const archive = useMutation({
    mutationFn: () => api.post<Garment>(`/garments/${garment.id}/archive`),
    onSuccess: async () => { await refresh(); onClose(); },
  });
  const busy = move.isPending || archive.isPending;

  function askToArchive() {
    const message = '옷장에서 빼요. 지우지는 않아요.';
    if (Platform.OS === 'web') {
      if (window.confirm(message)) archive.mutate();
    } else {
      Alert.alert('보관할까요?', message, [
        { text: '취소', style: 'cancel' },
        { text: '보관', onPress: () => archive.mutate() },
      ]);
    }
  }

  if (editing && analysis.data?.id && analysis.data.attributes) {
    return <GarmentEditor garment={garment} analysis={analysis.data} onCancel={() => setEditing(false)} onSaved={() => setEditing(false)} />;
  }
  return (
    <Card>
      <Body>{garment.displayName}</Body>
      {analysis.isPending && <Loading />}
      {analysis.data?.attributes && (
        <Muted>{[CATEGORY_KO[analysis.data.attributes.category ?? ''], analysis.data.attributes.subtype,
          analysis.data.attributes.colors?.[0]?.nameKo, analysis.data.attributes.material].filter(Boolean).join(' · ')}</Muted>
      )}
      {analysis.error && <Notice tone="error">{errorText(analysis.error)}</Notice>}
      {analysis.data === null && <Muted>AI가 제안한 옷이라 읽은 정보가 없어요.</Muted>}
      {!!analysis.data?.attributes && <Button label="고치기" kind="secondary" onPress={() => setEditing(true)} disabled={busy} />}
      <Button label={garment.ownership === 'OWNED' ? '사고 싶은 옷으로' : '내 옷으로'}
        kind="secondary" onPress={() => move.mutate()} busy={move.isPending} disabled={busy} />
      <Button label="보관" kind="secondary" onPress={askToArchive} disabled={busy} />
      <Button label="닫기" kind="secondary" onPress={onClose} disabled={busy} />
      {(move.error || archive.error) && <Notice tone="error">{errorText(move.error ?? archive.error)}</Notice>}
    </Card>
  );
}

const styles = StyleSheet.create({
  tabs: { flexDirection: 'row', backgroundColor: Colors.surface, borderRadius: 12, padding: 4, borderWidth: 1, borderColor: Colors.line },
  tab: { flex: 1, minHeight: 44, alignItems: 'center', justifyContent: 'center', borderRadius: 9 },
  tabOn: { backgroundColor: Colors.background },
  tabText: { fontSize: 15, color: Colors.muted },
  tabTextOn: { color: Colors.text, fontWeight: '700' },
  addRow: { flexDirection: 'row', gap: Spacing.two },
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: Spacing.two },
  cell: { width: '31.5%', gap: 2 },
  photo: { width: '100%', aspectRatio: 3 / 4, borderRadius: 10, backgroundColor: Colors.surface },
  name: { fontSize: 13, color: Colors.text, marginTop: 4 },
  reviewPhoto: { width: 84, height: 112, borderRadius: 10, backgroundColor: Colors.background },
  actions: { flexDirection: 'row', gap: Spacing.two },
  action: { flex: 1 },
});
