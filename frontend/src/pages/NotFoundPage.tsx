import { Link } from 'react-router';

/**
 * Client-side fallback for unmatched routes; does not set an HTTP status.
 */
function NotFoundPage() {
  return (
    <main>
      <h2>404 - Page Not Found</h2>
      <p>The requested page does not exist.</p>

      <Link to="/">Return to home</Link>
    </main>
  );
}

export default NotFoundPage;
