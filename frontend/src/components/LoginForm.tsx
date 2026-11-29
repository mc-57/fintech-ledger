import { useState, type SubmitEvent } from 'react';
import { Link } from 'react-router';
import './LoginForm.css';

type LoginFormProps = {
  // Callback supplied by App to notify it of a successful login.
  // void means no meaningful return value, not that the function does nothing.
  onLoginSuccess: () => void;
};

/**
 * Captures login credentials through controlled inputs and handles form submission.
 * The form currently simulates login; no credentials are verified by the backend yet.
 */
function LoginForm({ onLoginSuccess }: LoginFormProps) {
  // React state is the source of truth for each input's displayed value.
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    // Prevent default HTML form navigation/ full page reload so React can handle submission.
    event.preventDefault();

    // TODO: Call the login API and notify App only after authentication succeeds.
    onLoginSuccess();
  }

  return (
    <div>
      <form className="login-form" onSubmit={handleSubmit}>
        <h2>Login</h2>

        {/* Controlled inputs: value comes from state; onChange updates it with user input. */}
        <label htmlFor="email">Email</label>
        <input
          id="email"
          type="email"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          required
        />

        <label htmlFor="password">Password</label>
        <input
          id="password"
          type="password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          required
        />

        {/* Native form validation runs before normal submission; backend validation is still required. */}
        <button type="submit">Login</button>

        <p>
          Don't have an account? <Link to="/register">Register</Link>
        </p>
      </form>
    </div>
  );
}

export default LoginForm;
