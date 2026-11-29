import { useState, type SubmitEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import './LoginForm.css';

/**
 * Captures registration details; submission is simulated until UI-03.
 */
function RegisterForm() {
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');

  const navigate = useNavigate();

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();

    // TODO: Call the registration API before navigating on success.
    // Registration does not change App's authentication state.
    navigate('/login');
  }

  return (
    <form className="login-form" onSubmit={handleSubmit}>
      <label htmlFor="fullName">Full Name</label>
      <input
        id="fullName"
        value={fullName}
        onChange={(event) => setFullName(event.target.value)}
        required
      />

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
        id="paaswrod"
        type="password"
        value={password}
        onChange={(event) => setPassword(event.target.value)}
        required
      />

      <button type="submit">Register</button>

      <p>
        Already have an account? <Link to="/login">Login</Link>
      </p>
    </form>
  );
}

export default RegisterForm;
