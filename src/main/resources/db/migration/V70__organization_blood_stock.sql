-- V70: Blood stock status tracking for organizations
-- Allows blood banks to update availability of different blood groups

CREATE TYPE stock_level AS ENUM ('OUT_OF_STOCK', 'LOW', 'MODERATE', 'ADEQUATE', 'SURPLUS');

CREATE TABLE organization_blood_stock (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    blood_group blood_group NOT NULL,
    stock_level stock_level NOT NULL,
    units_available INTEGER, -- Number of units/bags available (optional)
    last_updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by UUID REFERENCES app_user(id),
    notes TEXT,

    -- Composite unique to track one stock entry per org+blood_group
    UNIQUE(organization_id, blood_group)
);

CREATE INDEX idx_org_blood_stock_organization ON organization_blood_stock(organization_id);
CREATE INDEX idx_org_blood_stock_blood_group ON organization_blood_stock(blood_group);
CREATE INDEX idx_org_blood_stock_level ON organization_blood_stock(stock_level);
CREATE INDEX idx_org_blood_stock_updated ON organization_blood_stock(last_updated_at DESC);

-- Add stock update history for auditing
CREATE TABLE organization_stock_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    stock_id UUID NOT NULL REFERENCES organization_blood_stock(id) ON DELETE CASCADE,
    blood_group blood_group NOT NULL,
    old_stock_level stock_level,
    new_stock_level stock_level NOT NULL,
    old_units INTEGER,
    new_units INTEGER,
    updated_by UUID REFERENCES app_user(id),
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_org_stock_history_stock_id ON organization_stock_history(stock_id);
CREATE INDEX idx_org_stock_history_created_at ON organization_stock_history(created_at DESC);

COMMENT ON TABLE organization_blood_stock IS 'Current blood stock levels for each blood group at organizations';
COMMENT ON TABLE organization_stock_history IS 'Audit log of blood stock level changes';
COMMENT ON COLUMN organization_blood_stock.stock_level IS 'Stock level: OUT_OF_STOCK, LOW, MODERATE, ADEQUATE, SURPLUS';
