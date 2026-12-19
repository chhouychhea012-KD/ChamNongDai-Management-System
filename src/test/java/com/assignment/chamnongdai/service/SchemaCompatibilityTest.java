package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.file.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class SchemaCompatibilityTest {
    @Autowired Store db;
    @Autowired Flyway flyway;
    @Test void migratedPostgresCatalogCapturesEveryColumnConstraintIndexTriggerAndFunction() throws Exception {
        flyway.validate();
        long files;
        try (var migrations = Files.list(Path.of("src/main/resources/db/migration"))) {
            files = migrations.filter(p -> p.getFileName().toString().matches("V[0-9]+(_[0-9]+)*__.*\\.sql")).count();
        }
        assertEquals(files, ((Number)db.one("SELECT count(*) AS n FROM flyway_schema_history WHERE success AND type='SQL'").get("n")).longValue());
        assertTrue(db.exists("SELECT version FROM flyway_schema_history WHERE version='129' AND success"));
        assertFalse(db.exists("SELECT version FROM flyway_schema_history WHERE NOT success"));
        String catalog = (String)db.one("""
            SELECT json_build_object(
                'columns',(SELECT json_agg(c ORDER BY table_name,ordinal_position) FROM
                    (SELECT table_name,column_name,ordinal_position,data_type,udt_name,is_nullable,column_default,
                        character_maximum_length,numeric_precision,numeric_scale FROM information_schema.columns
                     WHERE table_schema='public') c),
                'constraints',(SELECT json_agg(c ORDER BY table_name,name) FROM
                    (SELECT rel.relname AS table_name,con.conname AS name,con.contype AS kind,
                        pg_get_constraintdef(con.oid) AS definition FROM pg_constraint con
                     JOIN pg_class rel ON rel.oid=con.conrelid JOIN pg_namespace n ON n.oid=rel.relnamespace
                     WHERE n.nspname='public') c),
                'indexes',(SELECT json_agg(i ORDER BY tablename,indexname) FROM
                    (SELECT tablename,indexname,indexdef FROM pg_indexes WHERE schemaname='public') i),
                'triggers',(SELECT json_agg(t ORDER BY table_name,name) FROM
                    (SELECT rel.relname AS table_name,t.tgname AS name,pg_get_triggerdef(t.oid) AS definition
                     FROM pg_trigger t JOIN pg_class rel ON rel.oid=t.tgrelid JOIN pg_namespace n ON n.oid=rel.relnamespace
                     WHERE n.nspname='public' AND NOT t.tgisinternal) t),
                'functions',(SELECT json_agg(f ORDER BY name) FROM
                    (SELECT p.proname AS name,pg_get_functiondef(p.oid) AS definition FROM pg_proc p
                     JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.prokind='f') f),
                'views',(SELECT json_agg(v ORDER BY viewname) FROM
                    (SELECT viewname,definition FROM pg_views WHERE schemaname='public') v),
                'tables',(SELECT json_agg(tablename ORDER BY tablename) FROM pg_tables WHERE schemaname='public'),
                'history',(SELECT json_agg(h ORDER BY installed_rank) FROM
                    (SELECT installed_rank,version,script,checksum,success FROM flyway_schema_history) h)
            )::text AS inventory
            """).get("inventory");
        String configured = System.getenv("SCHEMA_CATALOG_OUTPUT");
        Path output = configured == null ? Path.of("target/schema-catalog.json") : Path.of(configured);
        Files.createDirectories(output.toAbsolutePath().getParent()); Files.writeString(output,catalog);
        System.out.println("PostgreSQL schema catalog exported; all " + files + " Flyway SQL migrations validated.");
    }
}
