-- Points of interest: hospitals, blood banks, landmarks for autocomplete and mapping

CREATE TYPE place_type AS ENUM ('HOSPITAL', 'BLOOD_BANK', 'CLINIC', 'LANDMARK', 'MOSQUE', 'SCHOOL', 'UNIVERSITY');

CREATE TABLE geo_place (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(255) NOT NULL,
    name_bn VARCHAR(255),
    place_type place_type NOT NULL,
    address TEXT,
    division_id UUID REFERENCES geo_division(id),
    latitude DECIMAL(10, 8) NOT NULL,
    longitude DECIMAL(11, 8) NOT NULL,
    phone VARCHAR(50),
    website VARCHAR(255),
    is_verified BOOLEAN NOT NULL DEFAULT false,
    verified_by UUID REFERENCES app_user(id),
    verified_at TIMESTAMP,
    popularity_score INTEGER DEFAULT 0, -- For ranking in autocomplete
    metadata JSONB, -- Store opening hours, services, etc.
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Spatial index for nearby place searches
CREATE INDEX idx_geo_place_location ON geo_place USING GIST (
    ll_to_earth(latitude, longitude)
);

CREATE INDEX idx_geo_place_type ON geo_place(place_type);
CREATE INDEX idx_geo_place_division ON geo_place(division_id);
CREATE INDEX idx_geo_place_verified ON geo_place(is_verified) WHERE is_verified = true;
CREATE INDEX idx_geo_place_popularity ON geo_place(popularity_score DESC);

-- Full-text search for place names (English + Bengali)
CREATE INDEX idx_geo_place_name_trgm ON geo_place USING gin (name gin_trgm_ops);
CREATE INDEX idx_geo_place_name_bn_trgm ON geo_place USING gin (name_bn gin_trgm_ops);

-- Sample seed data: Major hospitals in Dhaka
INSERT INTO geo_place (name, name_bn, place_type, address, latitude, longitude, phone, is_verified, popularity_score)
VALUES
('Dhaka Medical College Hospital', 'ঢাকা মেডিকেল কলেজ হাসপাতাল', 'HOSPITAL', 'Bakshibazar, Dhaka 1000', 23.7267, 90.3985, '+880-2-55165088', true, 100),
('Square Hospital', 'স্কয়ার হাসপাতাল', 'HOSPITAL', '18/F, Bir Uttam Qazi Nuruzzaman Sarak, Dhaka 1205', 23.7520, 90.3774, '+880-2-8159457', true, 95),
('United Hospital', 'ইউনাইটেড হাসপাতাল', 'HOSPITAL', 'Plot 15, Road 71, Gulshan, Dhaka 1212', 23.7925, 90.4078, '+880-2-9898989', true, 90),
('Labaid Hospital', 'লাবএইড হাসপাতাল', 'HOSPITAL', 'House 1, Road 4, Dhanmondi, Dhaka 1205', 23.7461, 90.3742, '+880-2-8616641', true, 85),
('Sandhani Blood Bank', 'সন্ধানী রক্ত ব্যাংক', 'BLOOD_BANK', 'DMCH Campus, Dhaka', 23.7267, 90.3985, '+880-2-9668690', true, 100);
