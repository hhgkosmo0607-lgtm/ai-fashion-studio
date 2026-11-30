import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { ApiError, api, errorText, postJson, uploadSizeChart, type SizeChartView } from '../../api/client'
import ui from '../../components/ui.module.css'
import styles from './SizeChartPanel.module.css'

// numbers stay text while typing so "54." can become "54.5"
type Row = { label: string; cm: Record<string, string> }

// display order and Korean names; widths (가슴, 허리…) are flat (단면) values
const MEASUREMENTS: [string, string][] = [
  ['LENGTH', '총장'], ['SHOULDER', '어깨'], ['CHEST', '가슴'], ['SLEEVE', '소매'], ['WAIST', '허리'],
  ['HIP', '엉덩이'], ['RISE', '밑위'], ['THIGH', '허벅지'], ['HEM', '밑단'], ['INSEAM', '인심'],
]

const WARNING_KO: Record<string, string> = {
  S1: '숫자가 이상해요', S2: '큰 사이즈인데 숫자가 작아요', S3: '읽은 항목이 너무 적어요',
  S4: '보내 준 사이즈가 표에 없어요', S5: '흐려서 확실하지 않은 칸이 있어요', S6: '옷 종류와 표 항목이 안 맞아요',
}

const warningText = (code: string) => {
  const [rule, , detail] = code.split(':')
  const names = Object.fromEntries(MEASUREMENTS)
  const readable = (detail ?? '').replace(/[A-Z]+/g, (k) => names[k] ?? k)
  return `${WARNING_KO[rule] ?? code}${readable ? ` (${readable})` : ''}`
}

const toRows = (chart: SizeChartView): Row[] =>
  (chart.rows ?? []).map((r) => ({
    label: r.label ?? '',
    cm: Object.fromEntries(Object.entries(r.cm ?? {}).map(([k, v]) => [k, String(v)])),
  }))

const toNumbers = (rows: Row[]) =>
  rows.map((r) => ({
    label: r.label,
    cm: Object.fromEntries(
      Object.entries(r.cm)
        .map(([k, v]) => [k, Number(v.replace(',', '.'))] as const)
        .filter(([, n]) => positive(n)),
    ),
  }))

const positive = (n: number) => !Number.isNaN(n) && n > 0

/** F3.4 on the garment card: upload a size chart, pick the bought size, fix numbers (docs/SIZE-CHART.md §5). */
export function SizeChartPanel({ garmentId }: { garmentId: string }) {
  const queryClient = useQueryClient()
  const key = ['size-chart', garmentId]
  const chart = useQuery({
    queryKey: key,
    queryFn: () =>
      api<SizeChartView>(`/garments/${garmentId}/size-chart`).catch((e) => {
        if (e instanceof ApiError && e.status === 404) return null
        throw e
      }),
    refetchInterval: (q) => (q.state.data?.status === 'PENDING' ? 3000 : false),
  })
  const [owned, setOwned] = useState('')
  const [rows, setRows] = useState<Row[]>([])
  const [pick, setPick] = useState('')
  const data = chart.data ?? undefined

  useEffect(() => {
    if (data) {
      setRows(toRows(data))
      setPick(data.ownedSize ?? '')
    }
  }, [data])

  const done = (c: SizeChartView) => queryClient.setQueryData(key, c)
  const upload = useMutation({ mutationFn: (file: File) => uploadSizeChart(garmentId, file, owned.trim() || undefined), onSuccess: done })
  const choose = useMutation({ mutationFn: (label: string) => postJson<SizeChartView>(`/size-charts/${data?.id}/size`, { label }), onSuccess: done })
  const confirm = useMutation({
    mutationFn: () => postJson<SizeChartView>(`/size-charts/${data?.id}/confirm`, { rows: toNumbers(rows), ownedSize: pick }),
    onSuccess: done,
  })
  const error = upload.error ?? choose.error ?? confirm.error

  const columns = MEASUREMENTS.filter(([k]) => rows.some((r) => r.cm[k] !== undefined))
  const editable = data?.status === 'NEEDS_REVIEW'
  const setCell = (i: number, k: string, value: string) =>
    setRows(rows.map((r, j) => (j !== i ? r : { ...r, cm: { ...r.cm, [k]: value } })))

  return (
    <div className={styles.panel}>
      {data?.status === 'PENDING' && <p className={ui.notice}>사이즈표를 읽고 있어요 (1분쯤)…</p>}
      {data?.status === 'FAILED' && (
        <p className={ui.error}>{data.errorCode === 'NOT_A_SIZE_CHART' ? '사이즈표를 찾지 못했어요. 표가 보이게 다시 캡처해 주세요.' : '사이즈표를 읽지 못했어요. 다시 올려 주세요.'}</p>
      )}
      {data?.status === 'CONFIRMED' && <p className={styles.saved}>{data.ownedSize} 사이즈로 저장됨{data.userEdited ? ' (직접 고침)' : ''}</p>}
      {data?.status === 'READY' && <p className={ui.notice}>산 사이즈를 골라 주세요.</p>}
      {editable && (
        <div className={ui.notice}>
          확인이 필요해요
          <ul className={styles.warnings}>{data.warnings?.map((w) => <li key={w}>{warningText(w)}</li>)}</ul>
          숫자를 고친 뒤 산 사이즈를 고르고 저장하세요.
        </div>
      )}

      {rows.length > 0 && data?.status !== 'PENDING' && data?.status !== 'FAILED' && (
        <div className={styles.scroll}>
          <table className={styles.table}>
            <thead>
              <tr><th>사이즈</th>{columns.map(([k, name]) => <th key={k}>{name}</th>)}</tr>
            </thead>
            <tbody>
              {rows.map((r, i) => (
                <tr key={r.label} className={r.label === (editable ? pick : data?.ownedSize) ? styles.owned : undefined}>
                  <td>{r.label}</td>
                  {columns.map(([k]) => (
                    <td key={k}>
                      {editable ? (
                        <input inputMode="decimal" value={r.cm[k] ?? ''} aria-label={`${r.label} ${k}`}
                          onChange={(e) => setCell(i, k, e.target.value)} />
                      ) : (r.cm[k] ?? '–')}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
          <p className={styles.hint}>cm · 가슴, 허리 같은 너비는 단면</p>
        </div>
      )}

      {(data?.status === 'READY' || editable) && (
        <div className={ui.row}>
          {rows.map((r) => (
            <button key={r.label} className={(editable ? pick : '') === r.label ? ui.button : ui.secondary}
              onClick={() => (editable ? setPick(r.label) : choose.mutate(r.label))}>{r.label}</button>
          ))}
        </div>
      )}
      {editable && (
        <button className={ui.button} disabled={!pick || confirm.isPending} onClick={() => confirm.mutate()}>
          {confirm.isPending ? '저장 중…' : `${pick || '사이즈'}로 저장`}
        </button>
      )}

      {data?.status !== 'PENDING' && (
        <div className={styles.upload}>
          <label className={ui.field}>
            산 사이즈 (모르면 비워 두세요)
            <input value={owned} onChange={(e) => setOwned(e.target.value)} placeholder="예: M, 95, 30" maxLength={20} />
          </label>
          <label className={`${ui.secondary} ${styles.file}`}>
            {upload.isPending ? '올리는 중…' : data ? '사이즈표 다시 올리기' : '+ 사이즈표 캡처 올리기'}
            <input type="file" accept="image/*" onChange={(e) => e.target.files?.[0] && upload.mutate(e.target.files[0])} />
          </label>
        </div>
      )}
      {error && <p className={ui.error}>{errorText(error)}</p>}
    </div>
  )
}
