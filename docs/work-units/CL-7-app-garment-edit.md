# CL-7 — 앱: 옷 정보 고치기, 내 옷 ↔ 사고 싶은 옷 옮기기, 보관 (작업자 단위)

근거: [PLAN-CLOSET.md](../PLAN-CLOSET.md) §7 "앱에서 아직 없는 것". 지금 앱의 옷장은 AI가 읽은 내용을 [맞아요]로 확인만 할 수 있고, 틀렸을 때 고칠 방법이 없다. 옷을 치울 방법도 없다.
기존 패턴: `mobile/src/app/closet.tsx` (`Review` 카드, `useApi`, `useMutation`, `errorText`), `mobile/src/components/ui.tsx` (`Card`, `Button`, `Notice`, `Muted`), `mobile/src/lib/api.ts`, 서버 API 타입 `mobile/src/api/schema.d.ts`.

## 서버 API (이미 있음, 고치지 않는다)

- `PATCH /api/v1/garments/{id}` 본문 `{ displayName?, ownership?: "OWNED"|"WISHLIST", sourceNote? }` → `GarmentView`
- `POST /api/v1/garments/{id}/archive` → `GarmentView` (상태 `ARCHIVED`. 지우지 않고 목록에서 빠짐)
- `GET /api/v1/garments/{id}/analysis` → `AnalysisView` (`attributes`: `category`, `subtype`, `colors[] {nameKo, nameEn, hex, role}`, `material`, `pattern`, `fit`, `length`, …)
- `POST /api/v1/analyses/{id}/confirm` 본문 `{ attributes }` → 확인된 분석 (고친 값을 그대로 넣으면 그 값으로 확정된다)

## 범위 (이 파일들만 만들거나 고친다)

- 새 `mobile/src/components/garment-editor.tsx`: 옷 하나를 고치는 카드
  - 이름 (`displayName`) 입력칸
  - 종류: 겉옷·상의·하의·원피스·신발·가방·액세서리 중 하나를 누르는 버튼 줄 (`category`)
  - 세부 종류 (`subtype`), 소재 (`material`) 입력칸
  - 첫 번째 색의 이름 (`colors[0].nameKo`) 입력칸. hex는 바꾸지 않는다 (색 칩으로만 보여 줌)
  - [저장]: 이름이 바뀌었으면 PATCH, 분석 값이 바뀌었으면 confirm에 고친 `attributes` 전체를 보낸다 (안 바뀐 필드는 받은 그대로)
  - [취소]
- `mobile/src/app/closet.tsx`
  - `Review` 카드 (확인할 옷): [맞아요] 옆에 [고치기] → `garment-editor`. 저장하면 확인된 것으로 끝난다
  - 옷 격자의 한 칸을 누르면 그 옷의 상세가 열린다 (같은 화면 안에서 펼침, 새 라우트 만들지 않음):
    - [고치기] → `garment-editor` (확인된 옷도 분석을 다시 confirm 하면 된다)
    - [사고 싶은 옷으로] / [내 옷으로] (지금 탭의 반대) → PATCH `ownership`
    - [보관] → 확인 창 ("옷장에서 빼요. 지우지는 않아요.") 뒤 archive
  - 저장·옮기기·보관 뒤 `['garments']`와 `['analysis', id]`를 무효화한다
- 한국어 문구는 기존 화면 문체 ("~해요")

## 하지 않는 것

- 서버 코드, `schema.d.ts`, 다른 화면 (오늘·코디·설정)
- 사진 바꾸기, 완전 삭제, 사이즈표

## 수용 기준

CHECK: cd mobile && npx tsc --noEmit
CHECK: cd mobile && npx expo lint

- [ ] 위 두 검사 통과
- [ ] `garment-editor`는 고친 값이 없으면 [저장]이 눌리지 않음
- [ ] 보관은 확인 창을 거침 (`Alert.alert`, 웹에서는 `window.confirm`)
