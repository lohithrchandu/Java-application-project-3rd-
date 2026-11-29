import { lazy, Suspense, useEffect, useRef, useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import AuthScreen from '../features/auth/AuthScreen';
import { ToastProvider, useToast } from '../shared/components';
import { getToken, setToken } from '../shared/api';
import { canAccessRolePath, readSession, roleHomePath } from '../shared/lib/domain';
import { Skeleton } from '../shared/components';
import AppShell from './AppShell';

const CustomerPage = lazy(() => import('../features/customer/CustomerPage'));
const RestaurantPage = lazy(() => import('../features/restaurant/RestaurantPage'));
const PartnerPage = lazy(() => import('../features/partner/PartnerPage'));
const AdminPage = lazy(() => import('../features/admin/AdminPage'));
const DemoPage = lazy(() => import('../shared/DemoPage'));

function DashboardFallback() {
  return <main className="page-content"><Skeleton lines={5} /></main>;
}

/** Owns the JWT-backed session and routes users to screens for their role. */
export default function App() {
  const [session, setSession] = useState(() => {
    const saved = readSession(getToken());
    if (!saved) setToken('');
    return saved;
  });

  return (
    <ToastProvider>
      <BrowserRouter>
        <RouteContent session={session} setSession={setSession} />
      </BrowserRouter>
    </ToastProvider>
  );
}

function RouteContent({ session, setSession }) {
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const expiredRef = useRef(false);

  useEffect(() => {
    function expireSession() {
      if (expiredRef.current) return;
      expiredRef.current = true;
      setToken('');
      localStorage.removeItem('food_email');
      localStorage.removeItem('food_role');
      setSession(null);
      navigate('/login', { replace: true });
      toast('Your session expired. Please sign in again.', 'error');
    }
    window.addEventListener('auth:expired', expireSession);
    return () => window.removeEventListener('auth:expired', expireSession);
  }, [navigate, setSession, toast]);

  useEffect(() => {
    if (location.pathname.startsWith('/login')) document.title = 'Sign in · Gather';
    else if (location.pathname.startsWith('/app')) document.title = 'Gather · Food delivery';
    else document.title = import.meta.env.DEV ? 'Gather · Component preview' : 'Gather · Food delivery';
  }, [location.pathname]);

  function authenticate(value) {
    expiredRef.current = false;
    localStorage.setItem('food_email', value.email);
    localStorage.setItem('food_role', value.role);
    setSession(value);
    navigate(roleHomePath(value.role), { replace: true });
  }

  return (
    <Suspense fallback={<DashboardFallback />}>
      <Routes>
        <Route path="/login" element={
          session
            ? <Navigate to={roleHomePath(session.role)} replace />
            : <AuthScreen onAuthenticated={authenticate} message={location.state?.message || ''} />
        } />
        <Route path="/app/*" element={
          session ? <AuthenticatedRoutes session={session} onSignOut={() => {
            setToken('');
            localStorage.removeItem('food_email');
            localStorage.removeItem('food_role');
            setSession(null);
            navigate('/login', { replace: true });
          }} /> : <Navigate to="/login" replace state={{ message: 'Please sign in to continue.' }} />
        } />
        <Route path="/__dev/components" element={
          import.meta.env.DEV ? <DemoPage /> : <Navigate to="/login" replace />
        } />
        <Route path="*" element={
          <Navigate to={session ? roleHomePath(session.role) : '/login'} replace />
        } />
      </Routes>
    </Suspense>
  );
}

function AuthenticatedRoutes({ session, onSignOut }) {
  const location = useLocation();
  const roleRoutes = {
    CUSTOMER: <Route path="customer/*" element={<CustomerPage />} />,
    RESTAURANT: <Route path="restaurant/*" element={<RestaurantPage />} />,
    DELIVERY_PARTNER: <Route path="partner/*" element={<PartnerPage />} />,
    ADMIN: <Route path="admin/*" element={<AdminPage />} />,
  };
  const routeName = {
    CUSTOMER: 'customer',
    RESTAURANT: 'restaurant',
    DELIVERY_PARTNER: 'partner',
    ADMIN: 'admin',
  }[session.role];

  if (!canAccessRolePath(session.role, location.pathname)) {
    return <Navigate to={roleHomePath(session.role)} replace />;
  }

  return (
    <AppShell session={session} onSignOut={onSignOut}>
      <Suspense fallback={<DashboardFallback />}>
        <Routes>
          {roleRoutes[session.role]}
          <Route index element={<Navigate to={`${routeName}/overview`} replace />} />
          <Route path="*" element={<Navigate to={`${routeName}/${session.role === 'CUSTOMER' ? 'browse' : 'overview'}`} replace />} />
        </Routes>
      </Suspense>
    </AppShell>
  );
}
