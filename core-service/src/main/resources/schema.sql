-- Core is the single bootstrap owner. No rewriting of existing columns or rows.
CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    notifications_enabled BOOLEAN DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS medical_cards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID UNIQUE NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    full_name VARCHAR(255) NOT NULL,
    height INTEGER,
    weight NUMERIC(5,2),
    blood_type VARCHAR(10) NOT NULL,
    allergies TEXT,
    diseases TEXT
);

-- The original application's Hibernate mappings use singular JSONB columns.
-- The old SQL bootstrap used PostgreSQL arrays; both are supported by the repository.
CREATE TABLE IF NOT EXISTS medication_schedule (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    medication_name VARCHAR(255) NOT NULL,
    scheduled_day JSONB NOT NULL,
    scheduled_time JSONB NOT NULL
);

CREATE TABLE IF NOT EXISTS chat_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID UNIQUE NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    messages JSONB NOT NULL
);

CREATE TABLE IF NOT EXISTS knowledge_base (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    disease_name VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    types TEXT NOT NULL,
    symptoms TEXT NOT NULL,
    causes TEXT NOT NULL
);

-- Minimal persistent delivery ledger, no email addresses or codes.
CREATE TABLE IF NOT EXISTS notification_deliveries (
    event_id UUID PRIMARY KEY,
    expires_at TIMESTAMPTZ NOT NULL
);
