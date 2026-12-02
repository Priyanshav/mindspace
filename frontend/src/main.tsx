/**
 * Where the app starts.
 *
 * The provider order matters and is not arbitrary:
 *
 *   ThemeProvider  outermost, because AuthProvider calls into it to apply the
 *                  theme saved on the account when a session is restored.
 *   AuthProvider   next, because almost everything below needs to know who is
 *                  signed in.
 *   ToastProvider  inside those, so a toast can be raised from anywhere.
 *   BrowserRouter  innermost of the providers, so routes can use all of them.
 *
 * Getting this order wrong produces a "must be used inside a Provider" error
 * at runtime rather than at compile time, which is why it is written down.
 */

import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import { AuthProvider } from './context/AuthContext';
import { ThemeProvider } from './context/ThemeContext';
import { ErrorBoundary } from './components/routing/ErrorBoundary';
import { ToastProvider } from './components/ui/Toast';
import './styles/global.css';

const container = document.getElementById('root');
if (!container) {
  // Cannot happen with the shipped index.html, but failing loudly beats a
  // blank page with nothing in the console.
  throw new Error('No #root element found in the page.');
}

createRoot(container).render(
  <StrictMode>
    <ErrorBoundary>
      <ThemeProvider>
        <AuthProvider>
          <ToastProvider>
            <BrowserRouter>
              <App />
            </BrowserRouter>
          </ToastProvider>
        </AuthProvider>
      </ThemeProvider>
    </ErrorBoundary>
  </StrictMode>,
);
