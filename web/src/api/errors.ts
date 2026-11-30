// Korean text for every error code the server sends (P5-01). Codes come from DomainException and the web layer.
export const ERROR_KO: Record<string, string> = {
  // upload and wardrobe
  UNSUPPORTED_IMAGE: 'JPG, PNG, WebP, HEIC 사진만 올릴 수 있어요.',
  IMAGE_TOO_LARGE: '사진이 너무 커요 (6400만 화소 이하).',
  UPLOAD_SIZE: '30MB 이하 사진만 올릴 수 있어요.',
  GARMENT_ARCHIVED: '보관함으로 옮긴 옷이에요. 다시 꺼낸 뒤 사용해 주세요.',
  GARMENT_NAME_REQUIRED: '옷 이름을 적어 주세요.',
  GARMENT_NAME_TOO_LONG: '옷 이름은 80자까지 쓸 수 있어요.',
  CROP_FROM_ORIGINAL: '원본이 아닌 정리된 사진에서 잘라 주세요.',
  IMAGE_NOT_IN_GARMENT: '이 옷의 사진이 아니에요.',
  IMAGE_MISSING: '저장된 사진 파일을 찾을 수 없어요.',
  // size charts (F3.4)
  SIZE_NOT_IN_CHART: '표에 없는 사이즈예요. 표의 사이즈 중에서 골라 주세요.',
  SIZE_CHART_NOT_READY: '사이즈표를 아직 읽는 중이거나 이미 바뀌었어요. 화면을 새로 고쳐 주세요.',
  SIZE_CHART_STATE: '사이즈표 상태가 바뀌었어요. 화면을 새로 고쳐 주세요.',
  SIZE_CHART_EMPTY: '사이즈가 하나 이상 있어야 해요.',
  UNKNOWN_MEASUREMENT: '알 수 없는 치수 항목이 있어요.',
  INVALID_SIZE_ROW: '사이즈 이름과 0보다 큰 숫자를 넣어 주세요.',
  // analysis and styling
  ANCHOR_NOT_CONFIRMED: '먼저 옷 분석을 확정해 주세요.',
  ANALYSIS_INVALID_STATE: '분석이 아직 끝나지 않았거나 이미 바뀌었어요. 화면을 새로 고쳐 주세요.',
  WARDROBE_INSUFFICIENT: '옷장에 옷이 부족해 6가지 코디를 만들 수 없어요.',
  STYLING_INVALID_STATE: '코디를 지금은 바꿀 수 없어요. 새로 추천받아 주세요.',
  OUTFIT_NOT_FOUND: '해당 코디를 찾을 수 없어요.',
  OUTFIT_POSITION_TAKEN: '같은 번호의 코디가 이미 있어요.',
  OUTFIT_POSITION_MISMATCH: '코디 번호가 맞지 않아요.',
  UNKNOWN_GARMENT: '옷장에 없는 옷이 들어 있어요.',
  SUGGESTION_NOT_ALLOWED: '내 옷장 모드에서는 옷장에 있는 옷만 쓸 수 있어요.',
  ANCHOR_MISSING: '기준 아이템이 모든 코디에 들어가야 해요.',
  NOT_OWNED: '관심 상품은 넣을 수 없어요 (내 옷만 가능).',
  ARCHIVED_GARMENT: '보관함으로 옮긴 옷은 쓸 수 없어요.',
  SLOT_CONFLICT: '같은 종류의 아이템이 두 개 있어요.',
  INCOMPLETE_OUTFIT: '상의와 하의(또는 원피스)가 필요해요.',
  LAYERING_TOO_TIGHT: '겹쳐 입기 어려운 조합이 있어요 (바깥 옷이 작아요).',
  DUPLICATE_OUTFIT: '다른 코디와 구성이 똑같아요.',
  // generation
  OUTFITS_NOT_APPROVED: '먼저 코디 6개를 승인해 주세요.',
  MODEL_NOT_APPROVED: '먼저 모델을 골라 주세요.',
  MODEL_ALREADY_APPROVED: '모델은 이미 정해졌어요.',
  NOT_A_MODEL_IMAGE: '모델 후보 사진이 아니에요.',
  APPEARANCE_FORBIDDEN_TERM: '모델 설명에 쓸 수 없는 표현이 있어요.',
  ASSET_REJECTED: '제외한 사진은 고를 수 없어요.',
  REGENERATION_LIMIT: '이 코디는 이미 많이 만들었어요. 있는 사진 중에서 골라 주세요.',
  // lookbook and export
  LOOKBOOK_INVALID_TRANSITION: '지금 단계에서는 할 수 없는 작업이에요.',
  LOOKBOOK_TITLE: '룩북 제목은 1–80자로 써 주세요.',
  NOT_READY_TO_COMPOSE: '사진 생성과 선택을 먼저 끝내 주세요.',
  COVER_MISSING: '커버 사진이 없어요.',
  LOOK_NOT_SELECTED: '코디마다 사진을 하나씩 골라 주세요.',
  SLIDES_MISSING: '먼저 룩북 페이지를 만들어 주세요.',
  SLIDE_FIELD_NOT_EDITABLE: '이 항목은 글자로 고칠 수 없어요.',
  SLIDE_TEXT_LENGTH: '글자는 200자까지 쓸 수 있어요.',
  EXPLAINER_TOPIC: '주제는 1–200자로 써 주세요.',
  EXPLAINER_CHOICE: '항목을 어떻게 처리할지 다시 골라 주세요.',
  EXPLAINER_INVALID_MANUSCRIPT: '원고의 장수나 내용 형식이 맞지 않아요. 내용을 확인해 주세요.',
  EXPLAINER_PENDING_ITEMS: '확인이 필요한 항목을 모두 처리해 주세요.',
  EXPLAINER_CONFIRM_WRONG: '틀림으로 표시된 내용을 그대로 둘지 한 번 더 확인해 주세요.',
  EXPLAINER_NOT_APPROVED: '원고를 먼저 완성해 주세요.',
  PUBLISHING_NOT_CONFIGURED: '인스타그램 게시가 아직 설정되지 않았어요. .env에 R2와 인스타그램 값을 넣어 주세요.',
  EXPORT_NOT_READY: '올릴 캐러셀이나 릴스를 먼저 만들어 주세요.',
  POST_KIND: '캐러셀이나 릴스만 올릴 수 있어요.',
  POST_UNCONFIRMED: '지난번 게시가 올라갔는지 아직 확인하지 못했어요. 인스타그램에서 직접 확인하거나 잠시 뒤 다시 눌러 주세요.',
  EXPLAINER_PHOTO_PENDING: '사진을 먼저 골라 주세요.',
  EXPLAINER_PHOTO_LIMIT: '이 사진은 더 만들 수 없어요.',
  EXPLAINER_PHOTO_MISSING: '사용할 사진을 찾을 수 없어요.',
  EXPLAINER_PHOTOS: '사진은 최대 16장까지 넣을 수 있어요.',
  EXPLAINER_DELETE_REQUIRES_SENTENCE: '문장만 뺄 수 있어요. 제목이나 표 칸은 고쳐 주세요.',
  EXPLAINER_IMAGE_STATE: '가장 최근에 만든 사진만 고를 수 있어요. 화면을 새로 고쳐 주세요.',
  EXPLAINER_INVALID_STATE: '지금 단계에서는 할 수 없는 작업이에요. 화면을 새로 고쳐 주세요.',
  EXPLAINER_NOT_FOUND: '글을 찾을 수 없어요.',
  EXPLAINER_NO_MANUSCRIPT: '원고가 아직 없어요.',
  EXPLAINER_TRANSLATION_NOT_READY: '중국어판이 아직 준비되지 않았어요.',
  EXPLAINER_UNKNOWN_ITEM: '없는 항목이에요. 화면을 새로 고쳐 주세요.',
  PHOTOS_NOT_READY: '사진을 아직 만들고 있어요. 다 되면 다시 눌러 주세요.',
  AUTO_BUSY: '이미 만들고 있는 자동 글이 있어요. 그 글의 원고와 검증이 끝난 뒤 다시 해 주세요.',
  AUTO_NO_TOPIC: '주제 풀이 비었어요. 주제를 넣거나 AI에게 제안받아 주세요.',
  AUTO_TOPIC: '주제는 2–200자로 써 주세요.',
  EXPORT_INVALID_STATE: '이 결과물은 지금 바꿀 수 없어요. 화면을 새로 고쳐 주세요.',
  ASSET_STALE: '코디가 바뀌기 전에 만든 사진이에요. 새로 만들어 주세요.',
  // jobs and platform
  JOB_NOT_BLOCKED: '멈춘 작업이 아니에요.',
  JOB_NOT_CANCELLABLE: '이미 진행 중이거나 끝난 작업은 취소할 수 없어요.',
  JOB_CONFLICT: '같은 작업이 이미 진행 중이에요.',
  JOB_INVALID_STATE: '작업 상태가 바뀌었어요. 화면을 새로 고쳐 주세요.',
  JOB_ATTEMPTS_EXHAUSTED: '여러 번 시도했지만 끝내지 못했어요.',
  NOT_FOUND: '찾을 수 없어요. 지워졌거나 주소가 틀렸어요.',
  CONFLICT: '다른 곳에서 먼저 바뀌었어요. 화면을 새로 고친 뒤 다시 해 주세요.',
  LOCKED: '비밀번호가 필요해요.',
  BAD_INPUT: '입력값이 올바르지 않아요.',
  INTERNAL: '서버에서 문제가 생겼어요. 잠시 뒤 다시 해 주세요.',
}

/**
 * What the manuscript check found (EXPLAINER_INVALID_MANUSCRIPT carries codes like "TEXT_TOO_LONG:3"). The limits
 * were measured with the renderer on 2026-11-27: longer text does not fit the page.
 */
export const MANUSCRIPT_KO: Record<string, string> = {
  TEXT_TOO_LONG: '본문이 120자를 넘어요',
  TITLE_TOO_LONG: '제목이 24자를 넘어요',
  TITLE_WORD_TOO_LONG: '제목에 띄어쓰기 없이 11자 넘는 낱말이 있어요 (줄이 안 바뀌어 넘쳐요)',
  TOO_MANY_SENTENCES: '문장이 너무 많아요',
  LABEL_TOO_LONG: '영어 머리글이 28자를 넘어요',
  DIAGRAM_DATA: '도식·표에 빈 칸이 있거나 형식이 맞지 않아요',
  DIAGRAM_MISSING: '도식 장에 도식이 없어요',
  COMPARISON_MISSING: '비교 장에 표가 없어요',
  PHOTO_SPEC: '사진 설명이 빠졌거나 사진이 들어갈 수 없는 장이에요',
  SAME_KIND_3_IN_ROW: '같은 종류의 장이 세 번 이어져요',
  POSITION: '장 번호가 맞지 않아요',
  SLIDE_COUNT: '장 수가 맞지 않아요',
  FIRST_NOT_COVER: '첫 장은 표지여야 해요',
  LAST_NOT_SUMMARY: '마지막 장은 요약이어야 해요',
  NO_DEFINITION: '정의 장이 없어요',
  TYPES_TOO_FEW: '장 종류가 너무 적어요',
  CAPTION_TOO_LONG: '게시글 캡션이 600자를 넘어요',
  PHOTOS_TOO_MANY: '사진 장이 허용한 수보다 많아요',
}

/** "TEXT_TOO_LONG:3, TITLE_TOO_LONG:5" → "3장: 본문이 120자를 넘어요 · 5장: 제목이 24자를 넘어요" */
export function manuscriptProblems(detail: string): string {
  return detail.split(',').map((p) => p.trim()).filter(Boolean).map((p) => {
    const [code, where] = p.split(':')
    const text = MANUSCRIPT_KO[code]
    if (!text) return p
    return where && /^\d+$/.test(where) ? `${where}장: ${text}` : text
  }).join(' · ')
}
