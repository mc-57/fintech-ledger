import AccountSummary from '../components/AccountSummary';

// TODO: Replace sample accounts with authenticated API data.
const accounts = [
  { id: 1, accountName: 'Savings', balance: 5000 },
  { id: 2, accountName: 'Current', balance: 2500 },
];

type DashboardPageProps = {
  // App supplies the logout handler and owns authentication state.
  onLogout: () => void;
};

/**
 * Displays sample accounts for the authenticated screen.
 */
function DashboardPage({ onLogout }: DashboardPageProps) {
  return (
    <>
      <main>
        <h2>My Accounts</h2>

        {/* Transform account objects into components. Stable IDs preserve each item's identity. */}
        {accounts.map((account) => (
          <AccountSummary
            key={account.id}
            accountName={account.accountName}
            accountBalance={account.balance}
          />
        ))}
      </main>

      {/* Delegate directly to App's logout handler. */}
      <button onClick={onLogout}>Logout</button>
    </>
  );
}

export default DashboardPage;
