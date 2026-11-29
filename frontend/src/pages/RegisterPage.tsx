import RegisterForm from '../components/RegisterForm';

/**
 * Composes the registration screen and delegates submission to RegisterForm.
 */
function RegisterPage() {
  return (
    <main>
      <h2>Create an account</h2>
      <RegisterForm />
    </main>
  );
}

export default RegisterPage;
