import React, { Suspense, lazy } from 'react';
import { BrowserRouter, Routes, Route, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { ExpenseProvider } from './context/ExpenseContext';
import { AppLayout } from './components/AppLayout';
import { AuthPage } from './pages/AuthPage';
import { DashboardPage } from './pages/DashboardPage';
import { TransactionsPage } from './pages/TransactionsPage';

// Lazy-load secondary and chart-heavy pages for faster initial bundle load
const BudgetsPage = lazy(() => import('./pages/BudgetsPage').then((m) => ({ default: m.BudgetsPage })));
const AnalyticsPage = lazy(() => import('./pages/AnalyticsPage').then((m) => ({ default: m.AnalyticsPage })));
const SavingsGoalsPage = lazy(() => import('./pages/SavingsGoalsPage').then((m) => ({ default: m.SavingsGoalsPage })));
const SettingsPage = lazy(() => import('./pages/SettingsPage').then((m) => ({ default: m.SettingsPage })));
const SmsTrackingPage = lazy(() => import('./pages/SmsTrackingPage').then((m) => ({ default: m.SmsTrackingPage })));

const TAB_TO_ROUTE = {
  dashboard: '/',
  transactions: '/transactions',
  budgets: '/budgets',
  'time-machine': '/budgets',
  analytics: '/analytics',
  goals: '/goals',
  'sms-tracking': '/settings/sms-tracking',
  settings: '/settings',
};

function getActiveTabFromPath(pathname) {
  if (pathname.startsWith('/transactions')) return 'transactions';
  if (pathname.startsWith('/budgets')) return 'budgets';
  if (pathname.startsWith('/analytics')) return 'analytics';
  if (pathname.startsWith('/goals')) return 'goals';
  if (pathname.startsWith('/settings/sms-tracking')) return 'sms-tracking';
  if (pathname.startsWith('/settings')) return 'settings';
  return 'dashboard';
}

function RouteFallback() {
  return (
    <div style={{ padding: '48px 24px', textAlign: 'center', color: 'var(--text-secondary)' }}>
      Loading workspace view...
    </div>
  );
}

export function SpendWiseApp() {
  const location = useLocation();
  const navigate = useNavigate();
  const activeTab = getActiveTabFromPath(location.pathname);

  const handleTabChange = (tabId) => {
    const targetRoute = TAB_TO_ROUTE[tabId] || '/';
    navigate(targetRoute);
  };

  return (
    <AppLayout activeTab={activeTab} onTabChange={handleTabChange}>
      <Suspense fallback={<RouteFallback />}>
        <Routes>
          <Route
            path="/"
            element={<DashboardPage onNavigateToTransactions={() => navigate('/transactions')} />}
          />
          <Route path="/transactions" element={<TransactionsPage />} />
          <Route path="/budgets" element={<BudgetsPage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          <Route path="/goals" element={<SavingsGoalsPage />} />
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="/settings/sms-tracking" element={<SmsTrackingPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Suspense>
    </AppLayout>
  );
}

function AuthRouter() {
  const { isAuthenticated, isLoading } = useAuth();

  if (isLoading) {
    return (
      <div className="auth-root-wrapper">
        <div style={{ textAlign: 'center', zIndex: 1 }}>
          <div className="brand-logo-mark" style={{ margin: '0 auto 16px auto', width: '48px', height: '48px' }}>
            <svg
              viewBox="0 0 28 28"
              fill="none"
              xmlns="http://www.w3.org/2000/svg"
              className="brand-svg"
            >
              <rect x="2" y="2" width="24" height="24" rx="7" fill="var(--accent-primary, #A9553D)" />
              <path
                d="M14 6V22M14 6C17.5 6 20.5 8.5 20.5 11.5C20.5 14.5 16 15.5 14 16C12 16.5 7.5 17.5 7.5 20.5"
                stroke="#FFFFFF"
                strokeWidth="2.2"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
              <circle cx="14" cy="14" r="1.8" fill="#FFFFFF" />
            </svg>
          </div>
          <div
            className="auth-btn-spinner"
            style={{
              margin: '0 auto 14px auto',
              borderColor: 'var(--color-border, #DCD6C9)',
              borderTopColor: 'var(--accent-primary, #A9553D)',
              width: '24px',
              height: '24px',
            }}
          />
          <p style={{ fontSize: '14px', color: 'var(--text-secondary, #77766C)', fontWeight: 500 }}>
            Restoring your private workspace...
          </p>
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    return <AuthPage />;
  }

  return (
    <ExpenseProvider>
      <SpendWiseApp />
    </ExpenseProvider>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <AuthRouter />
      </AuthProvider>
    </BrowserRouter>
  );
}
