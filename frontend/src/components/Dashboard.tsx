import AccountSummary from './AccountSummary';

// Sample account data for UI-01. Replace with authenticated API data later.
const accounts = [
  { id: 1, accountName: "Savings", balance: 5000 },
  { id: 2, accountName: "Current", balance: 2500 }
];

type DashboardProps = {
  // Callback supplied by App. Takes no arguments and returns no meaningful value.
  onLogout: () => void;
};

/**
 * Composes account summaries for the simulated authenticated screen.
 * Delegates logout to App, which owns the authentication state.
 */
function Dashboard({ onLogout }: DashboardProps) {
  return (
    <>
      <main>
        <h2>My Accounts</h2>

        {/* Transform account objects into components. Stable IDs preserve each item's identity. */}
        {accounts.map(account => (
          <AccountSummary
            key={account.id}
            accountName={account.accountName}
            accountBalance={account.balance}
          />
        ))}
      </main>

      {/* No wrapper handler is needed because logout requires no additional logic here. */}
      <button onClick={onLogout}>Logout</button>
    </>
  );
}

export default Dashboard;
