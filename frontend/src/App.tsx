import React, { useState, useEffect } from 'react';
import { CartProvider } from './context/CartContext';
import { CustomerOrderPage } from './pages/CustomerOrderPage';
import { LandingPage } from './pages/LandingPage';
import { AdminAuthProvider, useAdminAuth } from './context/AdminAuthContext';
import { AdminLoginPage } from './pages/admin/AdminLoginPage';
import { ReconciliationDashboardPage } from './pages/admin/ReconciliationDashboardPage';
import { ReconciliationOrderDetailPage } from './pages/admin/ReconciliationOrderDetailPage';
import { extractMachineIdFromUrl } from './utils/machine';

export const AdminRouter: React.FC = () => {
  const { isAuthenticated } = useAdminAuth();
  const [currentPath, setCurrentPath] = useState<string>(() =>
    typeof window !== 'undefined' ? window.location.pathname : '/admin'
  );

  useEffect(() => {
    const handlePopState = () => {
      setCurrentPath(window.location.pathname);
    };
    window.addEventListener('popstate', handlePopState);
    return () => window.removeEventListener('popstate', handlePopState);
  }, []);

  const navigate = (path: string) => {
    if (typeof window !== 'undefined' && window.history) {
      window.history.pushState({}, '', path);
    }
    setCurrentPath(path);
  };

  // If not authenticated, always show AdminLoginPage
  if (!isAuthenticated) {
    return (
      <AdminLoginPage
        onLoginSuccess={() => {
          // Preserve deep-linked /admin/reconciliation/:orderId path after login
          const isDetailDeepLink = /^\/admin\/reconciliation\/[a-zA-Z0-9_-]+$/.test(currentPath);
          if (!isDetailDeepLink) {
            navigate('/admin/reconciliation');
          }
        }}
      />
    );
  }

  // Check if viewing order detail: /admin/reconciliation/:orderId
  const detailMatch = currentPath.match(/^\/admin\/reconciliation\/([a-zA-Z0-9_-]+)$/);
  if (detailMatch && detailMatch[1] && detailMatch[1] !== 'orders') {
    return (
      <ReconciliationOrderDetailPage
        orderId={detailMatch[1]}
        onBack={() => navigate('/admin/reconciliation')}
      />
    );
  }

  // Default to Reconciliation Dashboard
  return (
    <ReconciliationDashboardPage
      onSelectOrder={(orderId) => {
        navigate(`/admin/reconciliation/${orderId}`);
      }}
    />
  );
};

export const App: React.FC = () => {
  const [pathname, setPathname] = useState<string>(() =>
    typeof window !== 'undefined' ? window.location.pathname : '/'
  );
  const [search, setSearch] = useState<string>(() =>
    typeof window !== 'undefined' ? window.location.search : ''
  );

  useEffect(() => {
    const handlePopState = () => {
      setPathname(window.location.pathname);
      setSearch(window.location.search);
    };
    window.addEventListener('popstate', handlePopState);
    return () => window.removeEventListener('popstate', handlePopState);
  }, []);

  const isAdminRoute = pathname.startsWith('/admin');

  if (isAdminRoute) {
    return (
      <AdminAuthProvider>
        <AdminRouter />
      </AdminAuthProvider>
    );
  }

  const machineId = extractMachineIdFromUrl(pathname, search);

  // Check if current URL is explicitly requesting the product ordering page
  const searchParams = new URLSearchParams(search);
  const isOrderView =
    pathname.includes('/order') ||
    pathname.includes('/catalog') ||
    searchParams.get('view') === 'order' ||
    searchParams.get('view') === 'catalog';

  const navigateToOrder = () => {
    const targetPath = `/machine/${machineId}/order`;
    if (typeof window !== 'undefined' && window.history) {
      window.history.pushState({}, '', targetPath);
    }
    setPathname(targetPath);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const navigateToLanding = () => {
    const targetPath = `/machine/${machineId}`;
    if (typeof window !== 'undefined' && window.history) {
      window.history.pushState({}, '', targetPath);
    }
    setPathname(targetPath);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  return (
    <CartProvider>
      {isOrderView ? (
        <CustomerOrderPage
          initialMachineId={machineId}
          onBackToLanding={navigateToLanding}
        />
      ) : (
        <LandingPage
          machineId={machineId}
          onStartShopping={navigateToOrder}
        />
      )}
    </CartProvider>
  );
};

export default App;
