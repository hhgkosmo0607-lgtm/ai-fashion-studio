import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Image } from 'expo-image';
import { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';

import { ItemTile, LookCard } from '@/components/look-card';
import { Body, Button, Card, H2, Loading, Muted, Notice, Screen } from '@/components/ui';
import { Colors, Spacing } from '@/constants/theme';
import { errorText, imageSource, useApi, type ClosetSet, type Garment } from '@/lib/api';
import { useGarments, useLookActions, useRecentSets, useSet } from '@/lib/queries';

/**
 * Making looks on request: optionally around one garment and with a wish in a line. One request gives looks from
 * owned clothes, looks that need one or two new items, and the list of those items ("살 만한 것").
 */
export default function LooksScreen() {
  const api = useApi();
  const client = useQueryClient();
  const garments = useGarments();
  const recent = useRecentSets();
  const actions = useLookActions();
  const [anchor, setAnchor] = useState<string | null>(null);
  const [notes, setNotes] = useState('');
  const [openId, setOpenId] = useState<string | undefined>();
  const open = useSet(openId);
  const request = useMutation({
    mutationFn: () => api.post<ClosetSet>('/closet/sets', { anchorGarmentId: anchor, userNotes: notes.trim() || null }),
    onSuccess: (value) => {
      setOpenId(value?.id);
      client.invalidateQueries({ queryKey: ['closet', 'sets'] });
    },
  });
  const choices = (garments.data ?? []).filter((g) => g.status === 'ACTIVE');
  const set = open.data;
  const looks = set?.looks ?? [];
  const owned = looks.filter((l) => l.group === 'OWNED');
  const buy = looks.filter((l) => l.group === 'BUY');
  // "사고 싶은 옷에 넣기" for an item the AI only described; remembered per set so the button turns into "넣었어요"
  const [kept, setKept] = useState<Record<string, true>>({});
  const keep = useMutation({
    mutationFn: (v: { setId: string; index: number }) => api.post<Garment>(`/closet/sets/${v.setId}/picks/${v.index}/wishlist`),
    onSuccess: (_garment, v) => {
      setKept((before) => ({ ...before, [`${v.setId}:${v.index}`]: true }));
      client.invalidateQueries({ queryKey: ['garments'] });
    },
  });
  const error = request.error ?? open.error ?? actions.rate.error ?? keep.error;
  const rate = (position: number) => (rating: 'LIKE' | 'DISLIKE') => actions.rate.mutate({ setId: set!.id!, position, rating });

  return (
    <Screen title="코디 짜기">
      <Card>
        <Muted>기준 옷 (선택. 안 고르면 옷장 전체에서 골라요)</Muted>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.choices}>
          {choices.map((g) => (
            <Pressable key={g.id} onPress={() => setAnchor(anchor === g.id ? null : g.id!)} accessibilityRole="button"
              accessibilityState={{ selected: anchor === g.id }} accessibilityLabel={g.displayName}>
              {g.primaryImageId ? (
                <Image source={imageSource(api.connection, g.primaryImageId)} style={[styles.choice, anchor === g.id && styles.chosen]} contentFit="cover" />
              ) : (
                <View style={[styles.choice, anchor === g.id && styles.chosen]} />
              )}
              {g.ownership === 'WISHLIST' && <Text style={styles.wish}>사고 싶은 옷</Text>}
            </Pressable>
          ))}
          {choices.length === 0 && <Muted>옷장에 확인된 옷이 없어요.</Muted>}
        </ScrollView>
        <Muted>바라는 점 (선택)</Muted>
        <TextInput style={styles.input} value={notes} onChangeText={setNotes} maxLength={200} placeholder="예: 주말 나들이, 너무 꾸민 느낌 없이"
          placeholderTextColor={Colors.muted} accessibilityLabel="바라는 점" />
        <Button label="코디 짜기" onPress={() => request.mutate()} busy={request.isPending} />
      </Card>
      {error && <Notice tone="error">{errorText(error)}</Notice>}

      {openId && open.isPending && <Loading />}
      {set?.status === 'SUGGESTING' && <Notice>코디를 짜는 중이에요. 1~2분 걸려요.</Notice>}
      {set?.status === 'FAILED' && <Notice tone="error">코디를 만들지 못했어요. {set.failure}</Notice>}
      {set?.status === 'READY' && (
        <>
          {!!set.notice && <Notice>{set.notice}</Notice>}
          {owned.length > 0 && <H2>가진 옷으로</H2>}
          {owned.map((look) => <LookCard key={look.position} look={look} garments={garments.byId} connection={api.connection} busy={actions.rate.isPending} onRate={rate(look.position!)} />)}
          {buy.length > 0 && <H2>이걸 사면</H2>}
          {buy.map((look) => <LookCard key={look.position} look={look} garments={garments.byId} connection={api.connection} busy={actions.rate.isPending} onRate={rate(look.position!)} />)}
          {(set.picks?.length ?? 0) > 0 && (
            <>
              <H2>살 만한 것</H2>
              <Card>
                {set.picks!.map((pick, index) => (
                  <View key={index} style={styles.pick}>
                    <ItemTile item={pick.item!} garment={garments.byId.get(pick.item?.garmentId ?? '')} connection={api.connection} />
                    <View style={{ flex: 1, gap: Spacing.one }}>
                      <Body>코디 {pick.looks?.length ?? 0}개에 들어가요</Body>
                      {!!pick.item?.material && <Muted>{[pick.item.colorNameKo, pick.item.material].filter(Boolean).join(' · ')}</Muted>}
                      {!pick.item?.garmentId && (kept[`${set.id}:${index}`]
                        ? <Muted>사고 싶은 옷에 넣었어요</Muted>
                        : <Button label="사고 싶은 옷에 넣기" kind="secondary" busy={keep.isPending && keep.variables?.index === index}
                            disabled={keep.isPending} onPress={() => keep.mutate({ setId: set.id!, index })} />)}
                    </View>
                  </View>
                ))}
              </Card>
            </>
          )}
        </>
      )}

      {(recent.data?.length ?? 0) > 0 && (
        <>
          <H2>지난 코디</H2>
          <Card>
            {recent.data!.map((item) => (
              <Pressable key={item.id} onPress={() => setOpenId(item.id)} style={styles.row} accessibilityRole="button">
                <Body style={{ flex: 1 }} numberOfLines={1}>{item.looks?.[0]?.titleKo ?? item.userNotes ?? '코디 세트'}</Body>
                <Muted>{item.status === 'READY' ? `${item.looks?.length ?? 0}개` : item.status === 'FAILED' ? '실패' : '만드는 중'} · {(item.createdAt ?? '').slice(5, 10)}</Muted>
              </Pressable>
            ))}
          </Card>
        </>
      )}
    </Screen>
  );
}

const styles = StyleSheet.create({
  choices: { gap: Spacing.two, paddingVertical: Spacing.one },
  choice: { width: 72, height: 96, borderRadius: 10, backgroundColor: Colors.background, borderWidth: 2, borderColor: 'transparent' },
  chosen: { borderColor: Colors.accent },
  wish: { fontSize: 10, color: Colors.noticeText, textAlign: 'center', marginTop: 2 },
  input: { minHeight: 50, borderWidth: 1, borderColor: Colors.line, borderRadius: 12, paddingHorizontal: 14, fontSize: 16, color: Colors.text, backgroundColor: Colors.background },
  pick: { flexDirection: 'row', gap: Spacing.three, alignItems: 'center' },
  row: { flexDirection: 'row', alignItems: 'center', gap: Spacing.two, minHeight: 46 },
});
