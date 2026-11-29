import { useState, useEffect } from "react";
import "./App.css";
import Header from "./components/Header.tsx";
import LoginForm from "./components/LoginForm.tsx";
import Dashboard from "./components/Dashboard.tsx";

/**
 * Root component that owns authentication state and decides which screen to display.
 * Authentication is simulated in UI-01; real credential verification belongs to the backend.
 */
function App() {
  const [isAuthenticated, setIsAuthenticated] = useState(false);

  // Synchronize an external browser property after React commits the UI.
  // The effect runs on mount and when isAuthenticated changes, not on every render.
  useEffect(() => {
    console.log("Effect executed"); // Temporary learning/debug output.
    document.title = isAuthenticated
      ? "Dashboard | Fintech Ledger"
      : "Login | Fintech Ledger";
  }, [isAuthenticated]);

  // Callback supplied to LoginForm; App remains responsible for updating its own state.
  function handleLoginSuccess() {
    setIsAuthenticated(true);
  }

  // Simulated logout; real token cleanup will be added during API integration.
  function handleLogout() {
    setIsAuthenticated(false);
  }

  return (
    <div>
      <Header />

      {/* Render only the appropriate screen. Pass callbacks, rather than calling them here. */}
      {isAuthenticated ? (
        <Dashboard onLogout={handleLogout} />
      ) : (
        <LoginForm onLoginSuccess={handleLoginSuccess} />
      )}
    </div>
  );
}

export default App;
