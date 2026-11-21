-- Hierarchical geographic divisions for Bangladesh
-- Supports: Division > District > City/Upazila > Area/Ward

CREATE TABLE geo_division (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    name_bn VARCHAR(100),
    code VARCHAR(20) UNIQUE NOT NULL,
    parent_id UUID REFERENCES geo_division(id),
    level VARCHAR(20) NOT NULL, -- DIVISION, DISTRICT, CITY, AREA
    latitude DECIMAL(10, 8),
    longitude DECIMAL(11, 8),
    bounds JSONB, -- GeoJSON polygon for map rendering
    population BIGINT,
    is_active BOOLEAN NOT NULL DEFAULT true,
    display_order INTEGER DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_geo_division_parent ON geo_division(parent_id) WHERE parent_id IS NOT NULL;
CREATE INDEX idx_geo_division_level ON geo_division(level);
CREATE INDEX idx_geo_division_code ON geo_division(code);
CREATE INDEX idx_geo_division_active ON geo_division(is_active) WHERE is_active = true;

-- Seed data: 8 divisions of Bangladesh
INSERT INTO geo_division (name, name_bn, code, level, latitude, longitude, display_order) VALUES
('Dhaka', 'ঢাকা', 'DIV-DHA', 'DIVISION', 23.8103, 90.4125, 1),
('Chittagong', 'চট্টগ্রাম', 'DIV-CHT', 'DIVISION', 22.3569, 91.7832, 2),
('Rajshahi', 'রাজশাহী', 'DIV-RAJ', 'DIVISION', 24.3745, 88.6042, 3),
('Khulna', 'খুলনা', 'DIV-KHL', 'DIVISION', 22.8456, 89.5403, 4),
('Barisal', 'বরিশাল', 'DIV-BAR', 'DIVISION', 22.7010, 90.3535, 5),
('Sylhet', 'সিলেট', 'DIV-SYL', 'DIVISION', 24.8949, 91.8687, 6),
('Rangpur', 'রংপুর', 'DIV-RAN', 'DIVISION', 25.7439, 89.2752, 7),
('Mymensingh', 'ময়মনসিংহ', 'DIV-MYM', 'DIVISION', 24.7471, 90.4203, 8);

-- Sample districts (Dhaka division only for now - more can be added via admin or seed scripts)
INSERT INTO geo_division (name, name_bn, code, level, parent_id, latitude, longitude, display_order)
SELECT 'Dhaka District', 'ঢাকা জেলা', 'DIS-DHA-DHA', 'DISTRICT', id, 23.7104, 90.4074, 1
FROM geo_division WHERE code = 'DIV-DHA';

INSERT INTO geo_division (name, name_bn, code, level, parent_id, latitude, longitude, display_order)
SELECT 'Gazipur', 'গাজীপুর', 'DIS-DHA-GAZ', 'DISTRICT', id, 23.9999, 90.4203, 2
FROM geo_division WHERE code = 'DIV-DHA';

INSERT INTO geo_division (name, name_bn, code, level, parent_id, latitude, longitude, display_order)
SELECT 'Narayanganj', 'নারায়ণগঞ্জ', 'DIS-DHA-NAR', 'DISTRICT', id, 23.6238, 90.4995, 3
FROM geo_division WHERE code = 'DIV-DHA';
