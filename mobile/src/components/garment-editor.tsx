import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';

import { Button, Card, Muted, Notice } from '@/components/ui';
import { Colors, Spacing } from '@/constants/theme';
import { errorText, request, useApi, type Analysis, type Garment } from '@/lib/api';

type Attributes = NonNullable<Analysis['attributes']>;
type Category = NonNullable<Attributes['category']>;

const CATEGORIES: { value: Category; label: string }[] = [
  { value: 'OUTER', label: '겉옷' }, { value: 'TOP', label: '상의' }, { value: 'BOTTOM', label: '하의' },
  { value: 'DRESS', label: '원피스' }, { value: 'SHOES', label: '신발' }, { value: 'BAG', label: '가방' },
  { value: 'ACCESSORY', label: '액세서리' },
];

type Shape = NonNullable<Attributes['shape']>;
type Option<T> = { value: NonNullable<T>; label: string };

const CLOTHES: Category[] = ['OUTER', 'TOP', 'BOTTOM', 'DRESS'];
// Same "applies to" table as GarmentShape.forCategory on the server, which drops the rest anyway.
const APPLIES: Record<keyof Shape, Category[]> = {
  fit: ['OUTER', 'TOP', 'DRESS'],
  lengthLevel: CLOTHES,
  legShape: ['BOTTOM'],
  skirtShape: ['BOTTOM', 'DRESS'],
  rise: ['BOTTOM'],
  warmth: CLOTHES,
  neckline: ['TOP', 'DRESS'],
  openFront: ['OUTER', 'TOP'],
  waterproof: ['OUTER', 'SHOES'],
  patternScale: ['OUTER', 'TOP', 'BOTTOM', 'DRESS', 'ACCESSORY'],
  shoeBulk: ['SHOES'],
  distressed: CLOTHES,
  bigLogo: ['OUTER', 'TOP', 'BOTTOM', 'DRESS', 'SHOES', 'BAG', 'ACCESSORY'],
  metal: ['OUTER', 'SHOES', 'BAG', 'ACCESSORY'],
  heel: ['SHOES'],
  shaft: ['SHOES'],
  deepNeck: ['TOP', 'DRESS'],
  sheen: ['OUTER', 'TOP', 'BOTTOM', 'DRESS', 'SHOES', 'BAG', 'ACCESSORY'],
  texture: CLOTHES,
};

const FIT: Option<Shape['fit']>[] = [
  { value: 'SLIM', label: '슬림' }, { value: 'REGULAR', label: '레귤러' }, { value: 'RELAXED', label: '여유' },
  { value: 'OVERSIZED', label: '오버' },
];
// Body-height steps in between (1, 3, 7, 9) have no chip; the nearest chip shows selected.
const LENGTH: Option<number>[] = [
  { value: 2, label: '허리' }, { value: 4, label: '엉덩이' }, { value: 5, label: '엉덩이 아래' },
  { value: 6, label: '허벅지' }, { value: 8, label: '무릎' }, { value: 10, label: '종아리' }, { value: 11, label: '발목' },
  { value: 12, label: '바닥' },
];
const LEG: Option<Shape['legShape']>[] = [
  { value: 'SKINNY', label: '스키니' }, { value: 'SLIM', label: '슬림' }, { value: 'TAPERED', label: '테이퍼드' },
  { value: 'STRAIGHT', label: '일자' }, { value: 'BOOTCUT', label: '부츠컷' }, { value: 'FLARE', label: '플레어' },
  { value: 'WIDE', label: '와이드' }, { value: 'BAGGY', label: '배기' },
];
const SKIRT: Option<Shape['skirtShape']>[] = [
  { value: 'PENCIL', label: '펜슬' }, { value: 'STRAIGHT', label: '일자' }, { value: 'A_LINE', label: 'A라인' },
  { value: 'PLEATED', label: '플리츠' }, { value: 'FLARE', label: '플레어' }, { value: 'TIERED', label: '티어드' },
];
const RISE: Option<Shape['rise']>[] = [
  { value: 'LOW', label: '로우' }, { value: 'MID', label: '미드' }, { value: 'HIGH', label: '하이' },
];
const WARMTH: Option<Shape['warmth']>[] = [
  { value: 'THIN', label: '얇음' }, { value: 'MEDIUM', label: '보통' }, { value: 'THICK', label: '두꺼움' },
];
const NECK: Option<Shape['neckline']>[] = [
  { value: 'CREW', label: '라운드' }, { value: 'V', label: '브이' }, { value: 'COLLARED', label: '칼라' },
  { value: 'MOCK', label: '모크넥' }, { value: 'TURTLE', label: '터틀넥' }, { value: 'HOODED', label: '후드' },
];
// Rarer necklines get no chip of their own; a stored one is shown as one extra chip.
const RARE_NECK: Option<Shape['neckline']>[] = [
  { value: 'SCOOP', label: '스쿱넥' }, { value: 'BOAT', label: '보트넥' }, { value: 'SQUARE', label: '스퀘어넥' },
  { value: 'HENLEY', label: '헨리넥' }, { value: 'OFF_SHOULDER', label: '오프숄더' }, { value: 'HALTER', label: '홀터넥' },
];
const OPEN_FRONT: Option<boolean>[] = [{ value: true, label: '열림' }, { value: false, label: '안 열림' }];
const WATERPROOF: Option<Shape['waterproof']>[] = [
  { value: 'NONE', label: '없음' }, { value: 'WATER_RESISTANT', label: '생활방수' }, { value: 'WATERPROOF', label: '방수' },
];
const PATTERN_SCALE: Option<Shape['patternScale']>[] = [
  { value: 'NONE', label: '무지' }, { value: 'MICRO', label: '아주 작게' }, { value: 'SMALL', label: '작게' },
  { value: 'MEDIUM', label: '보통' }, { value: 'LARGE', label: '크게' },
];
const SHOE_BULK: Option<Shape['shoeBulk']>[] = [
  { value: 'SLEEK', label: '날렵' }, { value: 'MEDIUM', label: '보통' }, { value: 'CHUNKY', label: '묵직' },
];
const YES_NO: Option<boolean>[] = [{ value: true, label: '있음' }, { value: false, label: '없음' }];
const METAL: Option<Shape['metal']>[] = [
  { value: 'NONE', label: '없음' }, { value: 'SILVER', label: '실버' }, { value: 'GOLD', label: '골드' },
  { value: 'ROSE_GOLD', label: '로즈골드' }, { value: 'GUNMETAL', label: '건메탈' }, { value: 'MIXED', label: '섞임' },
];
// LOW is up to 5 cm, which reads as a middle heel next to flats.
const HEEL: Option<Shape['heel']>[] = [
  { value: 'FLAT', label: '낮음(플랫)' }, { value: 'LOW', label: '중간' }, { value: 'HIGH', label: '높음' },
];
const SHAFT: Option<Shape['shaft']>[] = [
  { value: 'LOW', label: '낮음' }, { value: 'ANKLE', label: '발목' }, { value: 'MID_CALF', label: '종아리' },
  { value: 'KNEE', label: '무릎' }, { value: 'OVER_KNEE', label: '무릎 위' },
];
const DEEP_NECK: Option<boolean>[] = [{ value: true, label: '예' }, { value: false, label: '아니오' }];
const SHEEN: Option<Shape['sheen']>[] = [
  { value: 'MATTE', label: '무광' }, { value: 'SOFT', label: '은은함' }, { value: 'HIGH', label: '광택' },
];
const TEXTURE: Option<Shape['texture']>[] = [
  { value: 'SMOOTH', label: '매끈' }, { value: 'BRUSHED', label: '기모' }, { value: 'ROUGH', label: '거침' },
  { value: 'NAPPED', label: '스웨이드결' }, { value: 'RIBBED', label: '골지' }, { value: 'FUZZY', label: '털' },
  { value: 'QUILTED', label: '퀼팅' }, { value: 'PILE', label: '벨벳' }, { value: 'KNIT', label: '니트' },
];

function nearestLength(level: number | null | undefined) {
  if (level == null) return null;
  return LENGTH.reduce((best, o) => Math.abs(o.value - level) < Math.abs(best - level) ? o.value : best, LENGTH[0].value);
}

// The first chip, 모름, is unknown: the field is left out and the server reads it as null.
function ChipRow<T>({ label, value, options, onChange }: {
  label: string;
  value: T | null | undefined;
  options: Option<T>[];
  onChange: (value: NonNullable<T> | undefined) => void;
}) {
  const chips: { value: NonNullable<T> | undefined; label: string }[] = [{ value: undefined, label: '모름' }, ...options];
  return (
    <>
      <Muted>{label}</Muted>
      <View style={styles.categories}>
        {chips.map((item) => {
          const selected = (value ?? undefined) === item.value;
          return (
            <Pressable key={item.label} onPress={() => onChange(item.value)} accessibilityRole="button"
              accessibilityLabel={`${label} ${item.label}`} accessibilityState={{ selected }}
              style={[styles.category, selected && styles.selected]}>
              <Text style={[styles.categoryText, selected && styles.selectedText]}>{item.label}</Text>
            </Pressable>
          );
        })}
      </View>
    </>
  );
}

function ShapeEditor({ category, shape, onChange }: {
  category: Category;
  shape: Shape;
  onChange: (shape: Shape) => void;
}) {
  const [bottomKind, setBottomKind] = useState<'PANTS' | 'SKIRT' | null>(
    shape.legShape ? 'PANTS' : shape.skirtShape ? 'SKIRT' : null);
  const applies = (field: keyof Shape) => APPLIES[field].includes(category);
  const set = <K extends keyof Shape>(field: K) => (value: Shape[K]) => onChange({ ...shape, [field]: value });
  // Touching the length chips replaces the stored value; untouched, an in-between step (1, 3, 7, 9) is kept.
  const length = nearestLength(shape.lengthLevel);
  const rareNeck = RARE_NECK.find((o) => o.value === shape.neckline);
  const chooseBottom = (kind: 'PANTS' | 'SKIRT') => {
    setBottomKind(kind);
    onChange({ ...shape, legShape: kind === 'PANTS' ? shape.legShape : undefined,
      skirtShape: kind === 'SKIRT' ? shape.skirtShape : undefined });
  };

  return (
    <>
      {applies('fit') && <ChipRow label="핏" value={shape.fit} options={FIT} onChange={set('fit')} />}
      {applies('lengthLevel') && <ChipRow label="기장" value={length} options={LENGTH}
        onChange={(v) => onChange({ ...shape, lengthLevel: v })} />}
      {category === 'BOTTOM' && (
        <View style={styles.categories}>
          {(['PANTS', 'SKIRT'] as const).map((kind) => (
            <Pressable key={kind} onPress={() => chooseBottom(kind)} accessibilityRole="button"
              accessibilityState={{ selected: bottomKind === kind }}
              style={[styles.category, bottomKind === kind && styles.selected]}>
              <Text style={[styles.categoryText, bottomKind === kind && styles.selectedText]}>
                {kind === 'PANTS' ? '바지' : '치마'}
              </Text>
            </Pressable>
          ))}
        </View>
      )}
      {category === 'BOTTOM' && bottomKind === 'PANTS' &&
        <ChipRow label="바지 모양" value={shape.legShape} options={LEG} onChange={set('legShape')} />}
      {(category === 'DRESS' || (category === 'BOTTOM' && bottomKind === 'SKIRT')) &&
        <ChipRow label="치마 모양" value={shape.skirtShape} options={SKIRT} onChange={set('skirtShape')} />}
      {applies('rise') && <ChipRow label="허리 높이" value={shape.rise} options={RISE} onChange={set('rise')} />}
      {applies('warmth') && <ChipRow label="두께" value={shape.warmth} options={WARMTH} onChange={set('warmth')} />}
      {applies('neckline') && <ChipRow label="목" value={shape.neckline}
        options={rareNeck ? [...NECK, rareNeck] : NECK} onChange={set('neckline')} />}
      {applies('openFront') &&
        <ChipRow label="앞트임" value={shape.openFront} options={OPEN_FRONT} onChange={set('openFront')} />}
      {applies('waterproof') &&
        <ChipRow label="방수" value={shape.waterproof} options={WATERPROOF} onChange={set('waterproof')} />}
      {applies('patternScale') &&
        <ChipRow label="무늬 크기" value={shape.patternScale} options={PATTERN_SCALE} onChange={set('patternScale')} />}
      {applies('shoeBulk') &&
        <ChipRow label="신발 부피" value={shape.shoeBulk} options={SHOE_BULK} onChange={set('shoeBulk')} />}
      {applies('distressed') &&
        <ChipRow label="찢김 가공" value={shape.distressed} options={YES_NO} onChange={set('distressed')} />}
      {applies('bigLogo') && <ChipRow label="큰 로고" value={shape.bigLogo} options={YES_NO} onChange={set('bigLogo')} />}
      {applies('metal') && <ChipRow label="금속" value={shape.metal} options={METAL} onChange={set('metal')} />}
      {applies('heel') && <ChipRow label="굽" value={shape.heel} options={HEEL} onChange={set('heel')} />}
      {applies('shaft') && <ChipRow label="부츠 목" value={shape.shaft} options={SHAFT} onChange={set('shaft')} />}
      {applies('deepNeck') &&
        <ChipRow label="깊은 넥" value={shape.deepNeck} options={DEEP_NECK} onChange={set('deepNeck')} />}
      {applies('sheen') && <ChipRow label="광택" value={shape.sheen} options={SHEEN} onChange={set('sheen')} />}
      {applies('texture') && <ChipRow label="질감" value={shape.texture} options={TEXTURE} onChange={set('texture')} />}
    </>
  );
}

export function GarmentEditor({ garment, analysis, onCancel, onSaved }: {
  garment: Garment;
  analysis: Analysis;
  onCancel: () => void;
  onSaved: () => void;
}) {
  const api = useApi();
  const client = useQueryClient();
  const original = analysis.attributes!;
  const [name, setName] = useState(garment.displayName ?? '');
  const [category, setCategory] = useState<Attributes['category']>(original.category);
  const [subtype, setSubtype] = useState(original.subtype ?? '');
  const [material, setMaterial] = useState(original.material ?? '');
  const [colorName, setColorName] = useState(original.colors?.[0]?.nameKo ?? '');
  const [shape, setShape] = useState<Shape>(original.shape ?? {});
  const [shapeOpen, setShapeOpen] = useState(false);

  const nameChanged = name.trim() !== (garment.displayName ?? '');
  // The server sends unknown fields as null, the editor clears them to undefined: both mean unknown.
  const shapeChanged = (Object.keys(APPLIES) as (keyof Shape)[])
    .some((field) => (shape[field] ?? null) !== (original.shape?.[field] ?? null));
  const attributesChanged = category !== original.category || subtype !== (original.subtype ?? '')
    || material !== (original.material ?? '') || colorName !== (original.colors?.[0]?.nameKo ?? '') || shapeChanged;
  const canSave = !!name.trim() && (nameChanged || attributesChanged);

  const save = useMutation({
    mutationFn: async () => {
      if (nameChanged) {
        await request<Garment>(api.connection, `/garments/${garment.id}`, {
          method: 'PATCH', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ displayName: name.trim() }),
        });
      }
      // A draft must be confirmed even if only its name changed.
      if (attributesChanged || analysis.status === 'DRAFT') {
        const colors = original.colors?.map((color, index) => index === 0 ? { ...color, nameKo: colorName } : color);
        await api.post<Analysis>(`/analyses/${analysis.id}/confirm`, {
          attributes: { ...original, category, subtype, material, colors, shape },
        });
      }
    },
    onSuccess: async () => {
      await Promise.all([
        client.invalidateQueries({ queryKey: ['garments'] }),
        client.invalidateQueries({ queryKey: ['analysis', garment.id] }),
      ]);
      onSaved();
    },
  });

  return (
    <Card>
      <Muted>이름</Muted>
      <TextInput style={styles.input} value={name} onChangeText={setName} maxLength={80}
        placeholder="옷 이름" placeholderTextColor={Colors.muted} accessibilityLabel="옷 이름" />
      <Muted>종류</Muted>
      <View style={styles.categories}>
        {CATEGORIES.map((item) => (
          <Pressable key={item.value} onPress={() => setCategory(item.value)} accessibilityRole="button"
            accessibilityState={{ selected: category === item.value }}
            style={[styles.category, category === item.value && styles.selected]}>
            <Text style={[styles.categoryText, category === item.value && styles.selectedText]}>{item.label}</Text>
          </Pressable>
        ))}
      </View>
      <Muted>세부 종류</Muted>
      <TextInput style={styles.input} value={subtype} onChangeText={setSubtype} accessibilityLabel="세부 종류" />
      <Muted>소재</Muted>
      <TextInput style={styles.input} value={material} onChangeText={setMaterial} accessibilityLabel="소재" />
      <Muted>첫 번째 색 이름</Muted>
      <View style={styles.colorRow}>
        {!!original.colors?.[0]?.hex && <View style={[styles.swatch, { backgroundColor: original.colors[0].hex }]} />}
        <TextInput style={[styles.input, { flex: 1 }]} value={colorName} onChangeText={setColorName}
          editable={!!original.colors?.length} accessibilityLabel="첫 번째 색 이름" />
      </View>
      {!original.colors?.length && <Muted>읽힌 색이 없어서 색 이름을 고칠 수 없어요.</Muted>}
      <Button label={shapeOpen ? '모양 접기' : '모양 고치기'} kind="secondary" onPress={() => setShapeOpen(!shapeOpen)} />
      {shapeOpen && category && <ShapeEditor category={category} shape={shape} onChange={setShape} />}
      <View style={styles.actions}>
        <View style={styles.action}><Button label="취소" kind="secondary" onPress={onCancel} disabled={save.isPending} /></View>
        <View style={styles.action}><Button label="저장" onPress={() => save.mutate()} disabled={!canSave} busy={save.isPending} /></View>
      </View>
      {save.error && <Notice tone="error">{errorText(save.error)}</Notice>}
    </Card>
  );
}

const styles = StyleSheet.create({
  input: { minHeight: 46, borderWidth: 1, borderColor: Colors.line, borderRadius: 10, paddingHorizontal: Spacing.three, color: Colors.text, backgroundColor: Colors.background },
  categories: { flexDirection: 'row', flexWrap: 'wrap', gap: Spacing.two },
  category: { borderWidth: 1, borderColor: Colors.line, borderRadius: 10, paddingHorizontal: Spacing.three, paddingVertical: Spacing.two },
  selected: { backgroundColor: Colors.accent, borderColor: Colors.accent },
  categoryText: { color: Colors.text, fontSize: 14 },
  selectedText: { color: Colors.accentText },
  colorRow: { flexDirection: 'row', alignItems: 'center', gap: Spacing.two },
  swatch: { width: 28, height: 28, borderRadius: 14, borderWidth: 1, borderColor: Colors.line },
  actions: { flexDirection: 'row', gap: Spacing.two },
  action: { flex: 1 },
});
