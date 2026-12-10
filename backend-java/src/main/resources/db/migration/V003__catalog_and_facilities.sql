-- Phase05 only. No stock tables or seed records. Units are KG/grams and BDT/micro-BDT.
CREATE TABLE warehouses (
    id TEXT PRIMARY KEY NOT NULL,
    operator_id TEXT NOT NULL REFERENCES users(id),
    name TEXT NOT NULL,
    location TEXT NOT NULL,
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1))
) STRICT;
-- statement
CREATE TABLE warehouse_assignments (
    warehouse_id TEXT NOT NULL REFERENCES warehouses(id),
    user_id TEXT NOT NULL REFERENCES users(id),
    PRIMARY KEY (warehouse_id,user_id)
) STRICT;
-- statement
CREATE TABLE storage_units (
    id TEXT PRIMARY KEY NOT NULL,
    warehouse_id TEXT REFERENCES warehouses(id),
    code TEXT NOT NULL UNIQUE,
    storage_type TEXT NOT NULL CHECK (storage_type IN ('GENERAL','COLD','REFRIGERATED','VENTILATED')),
    capacity_grams INTEGER NOT NULL CHECK (capacity_grams BETWEEN 1 AND 1000000000000),
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1))
) STRICT;
-- statement
CREATE TABLE product_categories (
    id TEXT PRIMARY KEY NOT NULL,
    name TEXT NOT NULL UNIQUE
) STRICT;
-- statement
CREATE TABLE products (
    id TEXT PRIMARY KEY NOT NULL,
    category_id TEXT NOT NULL REFERENCES product_categories(id),
    name TEXT NOT NULL,
    shelf_life_days INTEGER NOT NULL CHECK (shelf_life_days > 0),
    min_temperature_centi_c INTEGER NOT NULL,
    max_temperature_centi_c INTEGER NOT NULL,
    requires_airflow INTEGER NOT NULL CHECK (requires_airflow IN (0,1)),
    CHECK (min_temperature_centi_c <= max_temperature_centi_c),
    UNIQUE (category_id,name)
) STRICT;
-- statement
CREATE TABLE product_storage_types (
    product_id TEXT NOT NULL REFERENCES products(id),
    storage_type TEXT NOT NULL CHECK (storage_type IN ('GENERAL','COLD','REFRIGERATED','VENTILATED')),
    PRIMARY KEY (product_id,storage_type)
) STRICT;
-- statement
CREATE TABLE storage_rates (
    id TEXT PRIMARY KEY NOT NULL,
    storage_unit_id TEXT NOT NULL REFERENCES storage_units(id),
    effective_from TEXT NOT NULL,
    period TEXT NOT NULL CHECK (period IN ('DAILY','MONTHLY_30_DAY')),
    base_micros_per_kg INTEGER NOT NULL CHECK (base_micros_per_kg BETWEEN 0 AND 1000000000000),
    energy_micros_per_kg INTEGER NOT NULL CHECK (energy_micros_per_kg BETWEEN 0 AND 1000000000000),
    ventilation_micros_per_kg INTEGER NOT NULL CHECK (ventilation_micros_per_kg BETWEEN 0 AND 1000000000000),
    currency TEXT NOT NULL DEFAULT 'BDT' CHECK (currency = 'BDT'),
    UNIQUE (storage_unit_id,effective_from)
) STRICT;
-- statement
ALTER TABLE product_categories ADD COLUMN active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1));
-- statement
ALTER TABLE product_categories ADD COLUMN description TEXT NOT NULL DEFAULT '';
-- statement
ALTER TABLE products ADD COLUMN active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1));
-- statement
ALTER TABLE products ADD COLUMN description TEXT NOT NULL DEFAULT '';
-- statement
ALTER TABLE products ADD COLUMN measurement_unit TEXT NOT NULL DEFAULT 'KG' CHECK (measurement_unit='KG');
-- statement
ALTER TABLE warehouses ADD COLUMN description TEXT NOT NULL DEFAULT '';
-- statement
ALTER TABLE storage_units ADD COLUMN min_temperature_centi_c INTEGER NOT NULL DEFAULT 0;
-- statement
ALTER TABLE storage_units ADD COLUMN max_temperature_centi_c INTEGER NOT NULL DEFAULT 0 CHECK (min_temperature_centi_c<=max_temperature_centi_c);
-- statement
ALTER TABLE storage_units ADD COLUMN has_airflow INTEGER NOT NULL DEFAULT 0 CHECK (has_airflow IN (0,1));
-- statement
CREATE UNIQUE INDEX ux_category_name_normalized ON product_categories(lower(trim(name)));
-- statement
CREATE UNIQUE INDEX ux_product_name_normalized ON products(category_id,lower(trim(name)));
-- statement
CREATE UNIQUE INDEX ux_unit_code_normalized ON storage_units(lower(trim(code)));
-- statement
CREATE INDEX ix_products_category_active ON products(category_id,active);
-- statement
CREATE INDEX ix_units_warehouse_type_active ON storage_units(warehouse_id,storage_type,active);
-- statement
CREATE INDEX ix_assignments_user ON warehouse_assignments(user_id,warehouse_id);
-- statement
CREATE INDEX ix_rates_unit_time ON storage_rates(storage_unit_id,effective_from);
-- statement
CREATE TRIGGER storage_rates_no_update BEFORE UPDATE ON storage_rates BEGIN SELECT RAISE(ABORT,'Rate snapshots are immutable'); END;
-- statement
CREATE TRIGGER storage_rates_no_delete BEFORE DELETE ON storage_rates BEGIN SELECT RAISE(ABORT,'Rate snapshots are retained'); END;
