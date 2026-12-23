import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import './styles.css';
import { AuthProvider, useAuth } from './lib/auth';
import { Layout } from './components/Layout';
import { Loading } from './components/ui';
import { LoginPage } from './pages/LoginPage';
import { ClientListPage } from './pages/ClientListPage';
import { ClientPage } from './pages/ClientPage';
import { FactFindPage } from './pages/FactFindPage';
import { NewClientPage } from './pages/NewClientPage';
import { HouseholdsPage } from './pages/HouseholdsPage';
import { AuditPage } from './pages/AuditPage';
import { TeamPage } from './pages/TeamPage';
import type { Permission } from './lib/types';

function RequireAuth({ children }: { children: React.ReactNode }) {
  const { user, loading } = useAuth();
  const location = useLocation();
  if (loading) return <Loading label="Signing you in" />;
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  return <>{children}</>;
}

function RequirePermission({ permission, children }: { permission: Permission; children: React.ReactNode }) {
  const { can } = useAuth();
  return can(permission) ? <>{children}</> : <Navigate to="/clients" replace />;
}

function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        element={
          <RequireAuth>
            <Layout />
          </RequireAuth>
        }
      >
        <Route path="/clients" element={<ClientListPage />} />
        <Route
          path="/clients/new"
          element={
            <RequirePermission permission="CLIENT_WRITE">
              <NewClientPage />
            </RequirePermission>
          }
        />
        <Route path="/clients/:id" element={<ClientPage />} />
        <Route path="/clients/:id/fact-find" element={<FactFindPage />} />
        <Route path="/households" element={<HouseholdsPage />} />
        <Route
          path="/audit"
          element={
            <RequirePermission permission="AUDIT_READ">
              <AuditPage />
            </RequirePermission>
          }
        />
        <Route
          path="/team"
          element={
            <RequirePermission permission="USER_MANAGE">
              <TeamPage />
            </RequirePermission>
          }
        />
        <Route path="*" element={<Navigate to="/clients" replace />} />
      </Route>
    </Routes>
  );
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <App />
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>,
);
