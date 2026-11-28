ALTER TABLE users DROP CONSTRAINT ck_users_email_normalized;

ALTER TABLE users ADD CONSTRAINT ck_users_email_normalized CHECK (
    email = lower(email)
    AND email !~ '^[[:space:][:cntrl:]]'
    AND email !~ '[[:space:][:cntrl:]]$'
);
