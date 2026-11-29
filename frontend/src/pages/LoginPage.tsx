import LoginForm from '../components/LoginForm';

type LoginPageProps = {
  onLoginSuccess: () => void;
};

/**
 * Composes the login screen and forwards App's callback to LoginForm.
 */
function LoginPage({ onLoginSuccess }: LoginPageProps) {
  return (
    <main>
      <h2>Welcome to Fintech Ledger</h2>
      <LoginForm onLoginSuccess={onLoginSuccess} />
    </main>
  );
}

export default LoginPage;
