import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router';
import App from './App.tsx';
import './index.css';

// Mount React into the root element defined in index.html.
// The non-null assertion (!) tells TypeScript that the element is expected to exist.
// StrictMode enables addtional development checks, including an extra effect setup/cleanup cycle.
// BrowserRouter enable client-side routing througout the application.
createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </StrictMode>,
);
