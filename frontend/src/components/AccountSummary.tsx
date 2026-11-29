import { useState } from "react";

// Required input data supplied by the parent component.
type AccountSummaryProps = {
  accountName: string;
  accountBalance: number;
};

/**
 * Displays one account and manages its balance visibility independently.
 * Props are read-only inputs; destructuring extracts the fields used by this component.
 */
function AccountSummary({ accountName, accountBalance }: AccountSummaryProps) {

  // Each mounted AccountSummary has its own state. Hide the balance initially.
  const [showBalance, setShowBalance] = useState(false)

  // Use a functional state updater because the next value depends on the previous value.
  function handleToggleBalance() {
    setShowBalance(previous => !previous)
  }

  return (
    <div>
      <h2>{accountName}</h2>
      
      {/* Conditional display only: masking a balance does not secure the underlying data. */}
      <p>
        Available balance: RM {showBalance ? accountBalance : "****"}
      </p>

       {/* Pass a function reference so React invokes it only when clicked. */}
      <button onClick={handleToggleBalance}>
        {showBalance ? "Hide Balance" : "Show Balance"}
      </button>
    </div>
  );
}

export default AccountSummary;
