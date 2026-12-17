ALTER TABLE users
    ADD COLUMN email VARCHAR(255),
    ADD COLUMN phone_number VARCHAR(32),
    ADD COLUMN full_name VARCHAR(255),
    ADD COLUMN password_hash VARCHAR(255);

CREATE UNIQUE INDEX uq_users_email ON users (email) WHERE email IS NOT NULL;
CREATE UNIQUE INDEX uq_users_phone_number ON users (phone_number) WHERE phone_number IS NOT NULL;
