import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { ApiError } from './api/client'
import { RouterProvider } from 'react-router'
import { router } from './app/routes'
import { LockGate } from './app/LockGate'
import './styles/tokens.css'

// a 401 means the session ended: the lock screen comes back, whether a read or a button ran into it
const toLockScreen = (error: unknown) => {
  if (error instanceof ApiError && error.status === 401) queryClient.invalidateQueries({ queryKey: ['auth'] })
}

const queryClient: QueryClient = new QueryClient({
  queryCache: new QueryCache({ onError: toLockScreen }),
  mutationCache: new MutationCache({ onError: toLockScreen }),
  defaultOptions: {
    queries: {
      // a 401 means the session ended: show the lock screen instead of retrying
      retry: (count, error) => !(error instanceof ApiError && error.status === 401) && count < 1,
      refetchOnWindowFocus: true,
    },
  },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <LockGate>
        <RouterProvider router={router} />
      </LockGate>
    </QueryClientProvider>
  </StrictMode>,
)
