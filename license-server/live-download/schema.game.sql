-- YORUR5R5 · SFGO-PC — add per-game licensing to the D1 `keys` table.
-- Backward compatible: existing keys default to shootingpoint. bundles table is
-- unchanged (SFGO bundles are namespaced by name prefix "sfgo:" in the worker).
-- Apply with:  npx wrangler d1 execute pb-licenses --local --file=schema.game.sql
--            npx wrangler d1 execute pb-licenses --remote --file=schema.game.sql
ALTER TABLE keys ADD COLUMN game TEXT NOT NULL DEFAULT 'shootingpoint';
