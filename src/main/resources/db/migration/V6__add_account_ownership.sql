-- SEC-03: Establish account ownership.
-- Initially nullable to accommodate existing accounts.
ALTER TABLE accounts
ADD COLUMN user_id BIGINT;

-- Ensure account owners reference valid registered users.
ALTER TABLE accounts
ADD CONSTRAINT fk_accounts_user
FOREIGN KEY (user_id) REFERENCES users(id);

-- Improve account retrieval by authenticated user.
CREATE INDEX idx_accounts_user_id
ON accounts(user_id);

-- TODO: Backfill existing account ownership before
--       enforcing NOT NULL in a subsequent migration
