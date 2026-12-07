-- V6 introduced user_id as nullable to allow existing accounts
-- to be migrated without violating the ownership constraint.
--
-- Now that existing accounts have been assigned owners and
-- the application enforces ownership during account creation,
-- make user_id mandatory at the database level.
--
-- Prerequisite: All existing accounts must have a valid user_id.

ALTER TABLE accounts
ALTER COLUMN user_id SET NOT NULL;