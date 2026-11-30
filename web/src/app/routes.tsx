import { createBrowserRouter } from 'react-router'
import { Layout } from './Layout'
import { DashboardPage } from '../features/dashboard/DashboardPage'
import { WardrobePage } from '../features/wardrobe/WardrobePage'
import { NewLookbookPage } from '../features/new-lookbook/NewLookbookPage'
import { AnalysisReviewPage } from '../features/analysis-review/AnalysisReviewPage'
import { StylingPage } from '../features/styling/StylingPage'
import { GenerationProgressPage } from '../features/generation-progress/GenerationProgressPage'
import { LookbookEditorPage } from '../features/lookbook-editor/LookbookEditorPage'
import { ResultsPage } from '../features/results/ResultsPage'
import { LookbooksPage } from '../features/lookbooks/LookbooksPage'
import { ExplainerListPage } from '../features/explainer/ExplainerListPage'
import { ExplainerPage } from '../features/explainer/ExplainerPage'

// S1–S9 (PRD §4). S2 → S3 → S5 → S6 → S7 → S8 is the wizard.
export const routes = [
  {
    element: <Layout />,
    children: [
      { path: '/', element: <DashboardPage /> },
      { path: '/lookbooks', element: <LookbooksPage /> },
      { path: '/lookbooks/new', element: <NewLookbookPage /> },
      { path: '/lookbooks/:id/analysis', element: <AnalysisReviewPage /> },
      { path: '/wardrobe', element: <WardrobePage /> },
      { path: '/lookbooks/:id/styling', element: <StylingPage /> },
      { path: '/lookbooks/:id/generation', element: <GenerationProgressPage /> },
      { path: '/lookbooks/:id/editor', element: <LookbookEditorPage /> },
      { path: '/lookbooks/:id/results', element: <ResultsPage /> },
      { path: '/explainers', element: <ExplainerListPage /> },
      { path: '/explainers/:id', element: <ExplainerPage /> },
    ],
  },
]

export const router = createBrowserRouter(routes)
