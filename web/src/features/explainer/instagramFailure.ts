/** Our own failure codes in Korean; Instagram's numbered errors keep its own words after a short Korean lead. */
const FAILURE_KO: Record<string, string> = {
  INSTAGRAM_NETWORK: '인스타그램에 연결하지 못했어요. 인터넷 연결을 확인하고 다시 눌러 주세요.',
  INSTAGRAM_INTERRUPTED: '앱이 꺼지거나 다시 켜지면서 멈췄어요. 다시 눌러 주세요.',
  INSTAGRAM_CONTAINER_TIMEOUT: '인스타그램이 제때 파일 준비를 끝내지 못했어요. 잠시 뒤 다시 눌러 주세요.',
  INSTAGRAM_STATUS: '인스타그램이 알 수 없는 상태를 알려 왔어요. 잠시 뒤 다시 눌러 주세요.',
  INSTAGRAM_RESPONSE: '인스타그램 답에 필요한 값이 없었어요. 잠시 뒤 다시 눌러 주세요.',
}

export function failureText(failure: string | null | undefined): string {
  if (!failure) return '올리지 못했어요.'
  const code = failure.split(':')[0].trim()
  if (FAILURE_KO[code]) return FAILURE_KO[code]
  if (code.startsWith('INSTAGRAM_CONTAINER_')) return '인스타그램이 파일을 받아들이지 않았어요 (형식·길이 문제일 수 있어요).'
  // "INSTAGRAM_190: publish: ..." — a numbered error from Instagram itself; its message is the most precise hint
  if (/^INSTAGRAM_\d+$/.test(code)) return `인스타그램이 거절했어요: ${failure.slice(failure.indexOf(':') + 1).trim()}`
  return `올리지 못했어요 (${failure})`
}
