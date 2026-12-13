CREATE TABLE product_conversations (
  id TEXT PRIMARY KEY,
  owner_id TEXT NOT NULL REFERENCES users(id),
  stock_type TEXT NOT NULL CHECK(stock_type IN ('OWNED','BATCH')),
  stock_id TEXT NOT NULL,
  version INTEGER NOT NULL CHECK(version>=0),
  updated_at TEXT NOT NULL,
  data TEXT NOT NULL CHECK(json_valid(data))
) STRICT;
-- statement
CREATE INDEX product_conversations_owner_stock ON product_conversations(owner_id,stock_type,stock_id,updated_at);
-- statement
CREATE TABLE conversation_ai_usage (
  id TEXT PRIMARY KEY,
  actor_id TEXT NOT NULL REFERENCES users(id),
  created_at TEXT NOT NULL,
  reserved_attempts INTEGER NOT NULL,
  reserved_tokens INTEGER NOT NULL
) STRICT;
-- statement
CREATE INDEX conversation_ai_usage_date ON conversation_ai_usage(created_at,actor_id);

