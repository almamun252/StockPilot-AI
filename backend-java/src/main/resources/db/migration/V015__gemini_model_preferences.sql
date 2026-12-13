ALTER TABLE user_ai_settings ADD COLUMN model_mode TEXT CHECK(model_mode IN ('AUTOMATIC','MANUAL'));
-- statement
ALTER TABLE user_ai_settings ADD COLUMN model_id TEXT;
