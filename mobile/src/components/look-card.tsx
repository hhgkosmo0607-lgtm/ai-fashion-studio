import { Image } from 'expo-image';
import { StyleSheet, Text, View } from 'react-native';

import { Body, Button, Card, H2, Muted } from '@/components/ui';
import { Colors, Spacing } from '@/constants/theme';
import { imageSource, type Garment, type Look, type LookItem } from '@/lib/api';
import type { Connection } from '@/lib/server';

/** Outer first, then down the body, small things last: the order a person reads an outfit. */
const SLOT_ORDER = ['OUTER', 'TOP', 'DRESS', 'BOTTOM', 'SHOES', 'BAG', 'ACCESSORY'];

export function sortItems(items: LookItem[]): LookItem[] {
  return [...items].sort((a, b) => order(a.slot) - order(b.slot));
}

function order(slot?: string) {
  const index = SLOT_ORDER.indexOf(slot ?? '');
  return index < 0 ? SLOT_ORDER.length : index;
}

/**
 * One look as garment cards. An owned garment shows its photo; a wishlist garment its photo and "사고 싶은 옷"; an item
 * the AI only describes has no photo: a color chip, its name and "새로 살 것".
 */
export function LookCard({ look, garments, connection, onRate, onWorn, worn, busy }: {
  look: Look;
  garments: Map<string, Garment>;
  connection: Connection;
  onRate?: (rating: 'LIKE' | 'DISLIKE') => void;
  onWorn?: () => void;
  worn?: boolean;
  busy?: boolean;
}) {
  return (
    <Card>
      <H2>{look.titleKo}</H2>
      <View style={styles.items}>
        {sortItems(look.items ?? []).map((item, index) => (
          <ItemTile key={`${item.garmentId ?? item.nameKo}-${index}`} item={item} garment={garments.get(item.garmentId ?? '')} connection={connection} />
        ))}
      </View>
      {!!look.why && <Body>{look.why}</Body>}
      {!!look.withThis && <Muted>이게 있으면: {look.withThis}</Muted>}
      {(look.palette?.length ?? 0) > 0 && (
        <View style={styles.palette}>
          {look.palette!.map((color, index) => (
            <View key={`${color.hex}-${index}`} style={styles.swatch}>
              <View style={[styles.dot, { backgroundColor: color.hex ?? Colors.line }]} />
              <Muted>{color.nameKo}</Muted>
            </View>
          ))}
        </View>
      )}
      {(onRate || onWorn) && (
        <View style={styles.actions}>
          {onWorn && <Button label={worn ? '오늘 입은 옷' : '이거 입음'} kind={worn ? 'secondary' : 'primary'} disabled={worn} busy={busy} onPress={onWorn} />}
          {onRate && <Button label={look.rating === 'LIKE' ? '좋아요 ✓' : '좋아요'} kind="secondary" disabled={busy} onPress={() => onRate('LIKE')} />}
          {onRate && <Button label={look.rating === 'DISLIKE' ? '별로 ✓' : '별로'} kind="secondary" disabled={busy} onPress={() => onRate('DISLIKE')} />}
        </View>
      )}
    </Card>
  );
}

export function ItemTile({ item, garment, connection }: { item: LookItem; garment?: Garment; connection: Connection }) {
  const imageId = garment?.primaryImageId;
  const label = item.garmentId ? (item.owned ? null : '사고 싶은 옷') : '새로 살 것';
  return (
    <View style={styles.tile}>
      {imageId ? (
        <Image source={imageSource(connection, imageId)} style={styles.photo} contentFit="cover" accessibilityLabel={item.nameKo} />
      ) : (
        <View style={[styles.photo, styles.described]}>
          <View style={[styles.bigDot, { backgroundColor: item.hex ?? Colors.line }]} />
        </View>
      )}
      {label && <Text style={styles.tag}>{label}</Text>}
      <Text style={styles.name} numberOfLines={2}>{item.nameKo}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  items: { flexDirection: 'row', flexWrap: 'wrap', gap: Spacing.two },
  tile: { width: 96, gap: Spacing.one },
  photo: { width: 96, height: 128, borderRadius: 10, backgroundColor: Colors.background },
  described: { alignItems: 'center', justifyContent: 'center', borderWidth: 1, borderColor: Colors.line, borderStyle: 'dashed' },
  bigDot: { width: 44, height: 44, borderRadius: 22, borderWidth: StyleSheet.hairlineWidth, borderColor: Colors.line },
  tag: { alignSelf: 'flex-start', fontSize: 11, fontWeight: '700', color: Colors.noticeText, backgroundColor: Colors.notice, paddingHorizontal: 6, paddingVertical: 2, borderRadius: 6, overflow: 'hidden' },
  name: { fontSize: 13, lineHeight: 18, color: Colors.text },
  palette: { flexDirection: 'row', flexWrap: 'wrap', gap: Spacing.three },
  swatch: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  dot: { width: 14, height: 14, borderRadius: 7, borderWidth: StyleSheet.hairlineWidth, borderColor: Colors.line },
  actions: { flexDirection: 'row', flexWrap: 'wrap', gap: Spacing.two, marginTop: Spacing.one },
});
