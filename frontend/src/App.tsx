import { useEffect, useState } from 'react';
import {
  Navigate,
  Route,
  Routes,
  useLocation,
  useNavigate,
} from 'react-router';
import './App.css';
import Header from './components/Header.tsx';
import DashboardPage from './pages/DashboardPage.tsx';
import LoginPage from './pages/LoginPage.tsx';
import NotFoundPage from './pages/NotFoundPage.tsx';
import RegisterPage from './pages/RegisterPage.tsx';

/**
 * Root component owns simulated authentication state and configures application routes.
 * Route guards control navigation only; backend APIs must enforce security.
 */
function App() {
  const [isAuthenticated, setIsAuthenticated] = useState(false);
  const navigate = useNavigate();
  const location = useLocation();

  // Synchronize the browser tab title with the current route.
  // Runs on initial mount and whenever the URL pathname changes.
  useEffect(() => {
    switch (location.pathname) {
      case '/register':
        document.title = 'Register | Fintech Ledger';
        break;

      case '/login':
        document.title = 'Login | Fintech Ledger';
        break;

      case '/dashboard':
        document.title = 'Dashboard | Fintech Ledger';
        break;

      default:
        document.title = 'Fintech Ledger';
    }
  }, [location.pathname]);

  // Passed through LoginPage to LoginForm; App owns the authentication state.
  function handleLoginSuccess() {
    setIsAuthenticated(true);
    navigate('/dashboard');
  }

  // Simulated logout; real token cleanup will be added during API integration.
  function handleLogout() {
    setIsAuthenticated(false);
    navigate('/login');
  }

  return (
    <div>
      <Header />

      <Routes>
        {/* Redirect the root URL to the default landing page. */}
        <Route path="/" element={<Navigate to="/register" replace />} />

        {/* Prevent authenticated users from accessing the login page. */}
        <Route
          path="/login"
          element={
            isAuthenticated ? (
              <Navigate to="/dashboard" replace />
            ) : (
              <LoginPage onLoginSuccess={handleLoginSuccess} />
            )
          }
        />

        {/* Redirect guests away from protected pages. */}
        <Route
          path="/dashboard"
          element={
            isAuthenticated ? (
              <DashboardPage onLogout={handleLogout} />
            ) : (
              <Navigate to="/login" replace />
            )
          }
        />

        {/* Registration is only available to unauthenticated users. */}
        <Route
          path="/register"
          element={
            isAuthenticated ? (
              <Navigate to="/dashboard" replace />
            ) : (
              <RegisterPage />
            )
          }
        />

        {/* Fallback route for unmatched URLs. */}
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </div>
  );
}

export default App;
