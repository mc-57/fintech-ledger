import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'

// Mount React into the root element defined in index.html.
// The non-null assertion (!) tells TypeScript that the element is expected to exist.
// StrictMode enables addtional development checks, including an extra effect setup/cleanup cycle.
createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
