import type { components } from '../../api/schema'

export type ExplainerView = components['schemas']['ExplainerView']
export type ManuscriptView = components['schemas']['ManuscriptView']
export type Slide = components['schemas']['Slide']
export type TranslationView = components['schemas']['TranslationView']

export const STATUS_KO: Record<string, string> = {
  DRAFT: '초안', WRITING: '원고 작성 중', VERIFYING: '검증 중', REVIEW: '검토 중',
  APPROVED: '완성', FAILED: '실패',
}

export const KIND_KO: Record<string, string> = {
  COVER: '표지', DEFINITION: '정의', DIAGRAM: '도식', COMPARISON: '비교', PHOTO: '사진',
  CARE: '관리법', STYLING_TIP: '코디 팁', ORIGIN: '유래', MYTH: '오해와 사실',
  CHECKLIST: '체크리스트', GLOSSARY: '용어', SUMMARY: '요약',
}

export const GENRE_KO: Record<string, string> = {
  HERITAGE: '헤리티지 (클래식)', MILITARY: '밀리터리', WORKWEAR: '워크웨어 (아메카지)', MINIMAL: '미니멀', STREET: '스트릿', SOFT: '소프트 (니트·로맨틱)',
}
