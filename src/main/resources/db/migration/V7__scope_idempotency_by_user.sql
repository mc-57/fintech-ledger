-- Introduce user ownership for idempotency records.
ALTER TABLE transfer_idempotency
    ADD COLUMN user_id BIGINT;

-- Backfill historical records using the source account's owner.
UPDATE transfer_idempotency ti
SET user_id = a.user_id
    FROM transfers t
JOIN accounts a ON a.id = t.from_account_id
WHERE ti.transfer_id = t.transfer_id;

-- Require every idempotency record to belong to a registered user.
ALTER TABLE transfer_idempotency
    ALTER COLUMN user_id SET NOT NULL;

ALTER TABLE transfer_idempotency
    ADD CONSTRAINT fk_idempotency_user
        FOREIGN KEY (user_id) REFERENCES users(id);

-- Replace global uniqueness with per-user uniqueness.
ALTER TABLE transfer_idempotency
DROP CONSTRAINT transfer_idempotency_idempotency_key_key;

ALTER TABLE transfer_idempotency
    ADD CONSTRAINT uq_idempotency_user_key
        UNIQUE (user_id, idempotency_key);