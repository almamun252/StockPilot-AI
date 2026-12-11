CREATE TABLE advisor_contexts(id TEXT PRIMARY KEY NOT NULL,owner_id TEXT NOT NULL REFERENCES users(id),batch_id TEXT NOT NULL REFERENCES storage_batches(id),context_hash TEXT NOT NULL,request_json TEXT NOT NULL,facts_json TEXT NOT NULL,created_at TEXT NOT NULL) STRICT;
-- statement
CREATE TABLE advisor_context_forecasts(context_id TEXT NOT NULL REFERENCES advisor_contexts(id),forecast_id TEXT NOT NULL REFERENCES market_forecasts(id),PRIMARY KEY(context_id,forecast_id)) STRICT;
-- statement
CREATE TABLE advisor_recommendations(id TEXT PRIMARY KEY NOT NULL,context_id TEXT NOT NULL REFERENCES advisor_contexts(id),action TEXT NOT NULL CHECK(action IN ('SELL_NOW','HOLD','PARTIAL_SELL','SELL_URGENTLY','WITHDRAW','INSUFFICIENT_DATA')),scenario_id TEXT NOT NULL,review_on TEXT NOT NULL,partial_kg TEXT NOT NULL,explanation TEXT NOT NULL,reason_codes_json TEXT NOT NULL,origin TEXT NOT NULL CHECK(origin IN ('AI_GENERATED','LOCAL_RULE_BASED','INSUFFICIENT_DATA')),provider_status TEXT NOT NULL,provider TEXT NOT NULL,model TEXT NOT NULL,language TEXT NOT NULL CHECK(language IN ('en','bn')),generated_at TEXT NOT NULL,expires_at TEXT NOT NULL,verification_status TEXT NOT NULL CHECK(verification_status='UNVERIFIED_PENDING_PHASE12')) STRICT;
-- statement
CREATE TABLE advisor_jobs(id TEXT PRIMARY KEY NOT NULL,context_id TEXT NOT NULL REFERENCES advisor_contexts(id),actor_id TEXT NOT NULL REFERENCES users(id),idempotency_key TEXT NOT NULL,request_hash TEXT NOT NULL,cache_key TEXT NOT NULL,status TEXT NOT NULL CHECK(status IN ('PENDING','COMPLETED','ABANDONED')),created_at TEXT NOT NULL,expires_at TEXT NOT NULL,result_id TEXT REFERENCES advisor_recommendations(id),UNIQUE(actor_id,idempotency_key)) STRICT;
-- statement
CREATE UNIQUE INDEX ux_pending_advisor_context ON advisor_jobs(cache_key) WHERE status='PENDING';
-- statement
CREATE TABLE advisor_usage(job_id TEXT PRIMARY KEY NOT NULL REFERENCES advisor_jobs(id),actor_id TEXT NOT NULL REFERENCES users(id),created_at TEXT NOT NULL,reserved_attempts INTEGER NOT NULL CHECK(reserved_attempts>0),reserved_tokens INTEGER NOT NULL CHECK(reserved_tokens>0)) STRICT;
-- statement
CREATE INDEX ix_advisor_usage_time ON advisor_usage(created_at,actor_id);
-- statement
CREATE INDEX ix_advisor_context_batch ON advisor_contexts(batch_id,created_at);
-- statement
CREATE INDEX ix_advisor_cache ON advisor_jobs(cache_key,status,created_at);
-- statement
CREATE TRIGGER advisor_contexts_no_update BEFORE UPDATE ON advisor_contexts BEGIN SELECT RAISE(ABORT,'Retained advisor history'); END;
-- statement
CREATE TRIGGER advisor_contexts_no_delete BEFORE DELETE ON advisor_contexts BEGIN SELECT RAISE(ABORT,'Retained advisor history'); END;
-- statement
CREATE TRIGGER advisor_context_forecasts_no_update BEFORE UPDATE ON advisor_context_forecasts BEGIN SELECT RAISE(ABORT,'Retained advisor history'); END;
-- statement
CREATE TRIGGER advisor_context_forecasts_no_delete BEFORE DELETE ON advisor_context_forecasts BEGIN SELECT RAISE(ABORT,'Retained advisor history'); END;
-- statement
CREATE TRIGGER advisor_recommendations_no_update BEFORE UPDATE ON advisor_recommendations BEGIN SELECT RAISE(ABORT,'Retained advisor history'); END;
-- statement
CREATE TRIGGER advisor_recommendations_no_delete BEFORE DELETE ON advisor_recommendations BEGIN SELECT RAISE(ABORT,'Retained advisor history'); END;
-- statement
CREATE TRIGGER advisor_usage_no_update BEFORE UPDATE ON advisor_usage BEGIN SELECT RAISE(ABORT,'Retained advisor history'); END;
-- statement
CREATE TRIGGER advisor_usage_no_delete BEFORE DELETE ON advisor_usage BEGIN SELECT RAISE(ABORT,'Retained advisor history'); END;
-- statement
CREATE TRIGGER advisor_jobs_no_delete BEFORE DELETE ON advisor_jobs BEGIN SELECT RAISE(ABORT,'Retained advisor request history'); END;
-- statement
CREATE TRIGGER advisor_job_transition BEFORE UPDATE ON advisor_jobs BEGIN
 SELECT CASE WHEN OLD.status!='PENDING' OR NEW.status NOT IN ('COMPLETED','ABANDONED') OR NEW.id!=OLD.id OR NEW.actor_id!=OLD.actor_id OR NEW.context_id!=OLD.context_id OR NEW.idempotency_key!=OLD.idempotency_key OR NEW.request_hash!=OLD.request_hash OR NEW.cache_key!=OLD.cache_key OR NEW.created_at!=OLD.created_at OR NEW.expires_at!=OLD.expires_at OR (NEW.status='COMPLETED' AND NEW.result_id IS NULL) THEN RAISE(ABORT,'Invalid advisor request transition') END;
END;
