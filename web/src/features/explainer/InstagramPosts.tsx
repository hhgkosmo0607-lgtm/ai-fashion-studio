import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, errorText, postJson, type ExportView } from '../../api/client'
import ui from '../../components/ui.module.css'
import styles from './ExplainerPage.module.css'
import { failureText } from './instagramFailure'

type PostView = { id: string; kind: string; status: string; permalink?: string | null; failure?: string | null }
type PostsView = { available: boolean; posts: PostView[] }

/** The last try ended without an answer from Instagram: the post may be up. */
function unconfirmed(post: PostView) {
  return post.failure?.startsWith('INSTAGRAM_UNCONFIRMED') ?? false
}

const KINDS = [['CAROUSEL', '캐러셀'], ['REEL', '릴스']] as const

/**
 * Posting to Instagram. Pressing a button is the go-ahead: the post goes up at once, marked as made with AI. A piece
 * is posted once per kind; after a failure the button comes back.
 */
export function InstagramPosts({ explainerId, exports }: { explainerId: string; exports?: ExportView[] }) {
  const queryClient = useQueryClient()
  const key = ['explainers', explainerId, 'posts']
  const posts = useQuery({
    queryKey: key,
    queryFn: () => api<PostsView>(`/explainers/${explainerId}/posts`),
    refetchInterval: (query) => (query.state.data?.posts.some((p) => p.status === 'PENDING') ? 5000 : false),
  })
  const request = useMutation({
    mutationFn: (kind: string) => postJson<PostsView>(`/explainers/${explainerId}/posts`, { kind }),
    onSuccess: (value) => queryClient.setQueryData(key, value),
  })
  const data = posts.data
  if (!data) return null
  return (
    <section className={ui.card} aria-label="인스타그램 게시">
      <h2 className={styles.zhTitle}>인스타그램에 게시</h2>
      {!data.available && <p className={styles.hint}>아직 설정되지 않았어요. <code>.env</code>에 R2와 인스타그램 값을 넣고 앱을 다시 켜면 버튼이 나와요.</p>}
      {data.available && <div className={styles.posts}>
        {KINDS.map(([kind, label]) => {
          // newest first: a failed post is followed by the retry, so the first one of a kind is the current one
          const post = data.posts.find((p) => p.kind === kind)
          const ready = exports?.find((e) => e.kind === kind)?.status === 'READY'
          return (
            <div key={kind} className={styles.post}>
              <strong>{label}</strong>
              {post?.status === 'PUBLISHED' && <span className={styles.ok}>올렸어요{post.permalink && <> · <a href={post.permalink} target="_blank" rel="noreferrer">보기</a></>}</span>}
              {post?.status === 'PENDING' && <span className={styles.hint}>올리는 중… (릴스는 몇 분 걸려요)</span>}
              {post?.status === 'FAILED' && (unconfirmed(post)
                ? <span className={ui.error}>올라갔는지 확인하지 못했어요. 인스타그램에서 먼저 확인해 주세요. 다시 누르면 올라갔는지부터 확인하고, 안 올라갔을 때만 새로 올려요.</span>
                : <span className={ui.error}>{failureText(post.failure)}</span>)}
              {(!post || post.status === 'FAILED') &&
                <button className={ui.button} disabled={!ready || request.isPending}
                  onClick={() => { if (window.confirm(`${label}를 지금 인스타그램에 올릴까요? 바로 공개돼요.`)) request.mutate(kind) }}>
                  {ready ? (post ? (unconfirmed(post) ? '확인하고 다시 올리기' : '다시 올리기') : `${label} 게시`) : `${label}를 먼저 만들어 주세요`}
                </button>}
            </div>
          )
        })}
      </div>}
      {request.isError && <p className={ui.error}>{errorText(request.error)}</p>}
    </section>
  )
}
