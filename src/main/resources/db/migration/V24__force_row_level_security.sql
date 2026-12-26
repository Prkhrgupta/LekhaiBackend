-- RLS policies are not applied to the table owner unless the table is marked
-- FORCE ROW LEVEL SECURITY. The app connects as the same role that owns the
-- tables (Flyway runs as it), so before this migration the shop isolation
-- policies created in V6 were never enforced.

-- 1. Force RLS on every table that already has RLS enabled.
DO $$
DECLARE
    t RECORD;
BEGIN
    FOR t IN
        SELECT c.relname
        FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname = current_schema()
          AND c.relkind = 'r'
          AND c.relrowsecurity
    LOOP
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', t.relname);
        RAISE NOTICE 'FORCE ROW LEVEL SECURITY on table "%"', t.relname;
    END LOOP;
END;
$$;

-- 2. Make future policies created via the V6 helpers force RLS too.
CREATE OR REPLACE PROCEDURE create_shop_isolation_policy(
    p_table_name TEXT,
    p_policy_name TEXT DEFAULT 'shop_isolation'
)
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', p_table_name);
    EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', p_table_name);

    EXECUTE format('
        CREATE POLICY %I ON %I
            FOR ALL
            USING (
                shop_code = current_setting(''app.shop_code'', false)::INTEGER
                OR
                shop_code = 0
            )
            WITH CHECK (
                shop_code = current_setting(''app.shop_code'', false)::INTEGER
            )',
        p_policy_name,
        p_table_name
    );

    RAISE NOTICE 'RLS policy "%" created on table "%"', p_policy_name, p_table_name;
END;
$$;

CREATE OR REPLACE PROCEDURE create_shop_isolation_policy_with_bypass(
    p_table_name TEXT,
    p_policy_name TEXT DEFAULT 'shop_isolation'
)
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', p_table_name);
    EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', p_table_name);

    EXECUTE format('
        CREATE POLICY %I ON %I
            FOR ALL
            USING (
                current_setting(''app.bypass_rls'', false)::BOOLEAN = true
                OR
                shop_code = current_setting(''app.shop_code'', false)::INTEGER
                OR
                shop_code = 0
            )
            WITH CHECK (
                current_setting(''app.bypass_rls'', false)::BOOLEAN = true
                OR
                shop_code = current_setting(''app.shop_code'', false)::INTEGER
            )',
        p_policy_name,
        p_table_name
    );

    RAISE NOTICE 'RLS policy "%" created on table "%" with bypass option', p_policy_name, p_table_name;
END;
$$;
