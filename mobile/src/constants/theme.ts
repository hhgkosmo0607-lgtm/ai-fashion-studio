import '@/global.css';

/** One warm, light look (the same paper and ink as the web app). */
export const Colors = {
  background: '#F4F0E9',
  surface: '#FFFDF9',
  line: '#E3DCCF',
  text: '#221C16',
  muted: '#7A6F62',
  accent: '#5C3D2E',
  accentText: '#FFF8EE',
  notice: '#FBF5E6',
  noticeText: '#6B4A12',
  danger: '#A8392B',
  ok: '#2F6B3A',
} as const;

export const Spacing = { half: 2, one: 4, two: 8, three: 16, four: 24, five: 32 } as const;
export const Radius = 14;
export const MaxContentWidth = 640;
