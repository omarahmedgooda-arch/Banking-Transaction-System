import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import App from './App';
import { AuthProvider } from './auth';
import { ToastProvider } from './components/Toast';
import { PrefsProvider } from './prefs';
import { QuickAddProvider } from './coach';
import { BalanceProvider } from './components/Balance';
import './styles.css';
import { registerServiceWorker } from './push';

registerServiceWorker();

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <BrowserRouter>
      <PrefsProvider>
        <ToastProvider>
          <AuthProvider>
            <BalanceProvider>
            <QuickAddProvider>
              <App />
            </QuickAddProvider>
            </BalanceProvider>
          </AuthProvider>
        </ToastProvider>
      </PrefsProvider>
    </BrowserRouter>
  </React.StrictMode>,
);
