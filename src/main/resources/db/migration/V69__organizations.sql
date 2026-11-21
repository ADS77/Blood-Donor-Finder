-- V69: Organizations (hospitals, blood banks, NGOs) for fallback blood sourcing
-- Allows users to find nearby blood banks when individual donors are unavailable

CREATE TYPE organization_type AS ENUM ('HOSPITAL', 'BLOOD_BANK', 'NGO', 'CLINIC');

CREATE TYPE verification_status AS ENUM ('PENDING', 'VERIFIED', 'REJECTED', 'SUSPENDED');

CREATE TABLE organization (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(200) NOT NULL,
    name_bn VARCHAR(200), -- Bengali name
    type organization_type NOT NULL,

    -- Contact information
    phone VARCHAR(20),
    email VARCHAR(100),
    website VARCHAR(200),

    -- Location
    address TEXT NOT NULL,
    address_bn TEXT, -- Bengali address
    latitude DECIMAL(10, 8) NOT NULL,
    longitude DECIMAL(11, 8) NOT NULL,
    district VARCHAR(100),
    city VARCHAR(100),

    -- Details
    description TEXT,
    description_bn TEXT,
    operating_hours JSONB, -- {monday: "9AM-5PM", tuesday: "9AM-5PM", ...}
    services JSONB, -- Array of services offered

    -- Verification
    verification_status verification_status NOT NULL DEFAULT 'PENDING',
    verified_by UUID REFERENCES app_user(id),
    verified_at TIMESTAMP,
    rejection_reason TEXT,

    -- Stats
    follower_count INTEGER NOT NULL DEFAULT 0,
    rating DECIMAL(3, 2), -- Average rating (1.00 to 5.00)
    review_count INTEGER NOT NULL DEFAULT 0,

    -- Metadata
    logo_url VARCHAR(500),
    photos JSONB, -- Array of photo URLs
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    is_featured BOOLEAN NOT NULL DEFAULT FALSE,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by UUID REFERENCES app_user(id)
);

CREATE INDEX idx_organization_type ON organization(type);
CREATE INDEX idx_organization_location ON organization USING GIST(ll_to_earth(latitude, longitude));
CREATE INDEX idx_organization_district ON organization(district);
CREATE INDEX idx_organization_verification ON organization(verification_status);
CREATE INDEX idx_organization_active ON organization(is_active, is_featured);
CREATE INDEX idx_organization_name_trgm ON organization USING gin(name gin_trgm_ops);

COMMENT ON TABLE organization IS 'Hospitals, blood banks, and NGOs for fallback blood sourcing';
COMMENT ON COLUMN organization.operating_hours IS 'JSON object with day-of-week keys and time range values';
COMMENT ON COLUMN organization.services IS 'Array of services: ["Blood donation", "Blood screening", "Emergency services"]';
