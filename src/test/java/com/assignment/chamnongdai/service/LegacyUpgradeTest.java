package com.assignment.chamnongdai.service;

import java.sql.*;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class LegacyUpgradeTest {
    @Test void resumesAnIntermediateDevelopmentBuild(@org.junit.jupiter.api.io.TempDir java.nio.file.Path previous)
            throws Exception {
        String schema = "release_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("DB_URL"), user = System.getenv("DB_USER"), password = System.getenv("DB_PASSWORD");
        var laterAdditions = java.util.Set.of("58", "64", "65", "66", "67");
        try (var migrations = java.nio.file.Files.list(java.nio.file.Path.of("src/main/resources/db/migration"))) {
            for (var path : migrations.toList()) {
                String version = path.getFileName().toString().split("__")[0].substring(1);
                int major=Integer.parseInt(version.split("_")[0]);
                if (major<=72 && !laterAdditions.contains(version)) java.nio.file.Files.copy(path, previous.resolve(path.getFileName()));
            }
        }
        Flyway.configure().dataSource(url,user,password).schemas(schema)
                .locations("filesystem:" + previous.toAbsolutePath()).load().migrate();
        try (Connection c = DriverManager.getConnection(url,user,password); Statement st = c.createStatement()) {
            c.setSchema(schema);
            try(ResultSet r=st.executeQuery("SELECT max(split_part(version,'.',1)::integer) FROM flyway_schema_history WHERE success")){
                assertTrue(r.next());assertEquals(72,r.getInt(1));
            }
            st.executeUpdate("INSERT INTO app_user(id,email,display_name,password_hash,role) VALUES(301,'old-owner@example.test','Owner','fixture','CLIENT')");
            st.executeUpdate("INSERT INTO wedding(id,owner_id,name,bride,groom,venue,event_date,fx) VALUES(201,301,'Old build','A','B','Hall',current_date,4000)");
        }
        Flyway.configure().dataSource(url,user,password).schemas(schema).outOfOrder(true).load().migrate();
        try (Connection c = DriverManager.getConnection(url,user,password); Statement st = c.createStatement()) {
            c.setSchema(schema);
            try (ResultSet r = st.executeQuery("SELECT name,owner_id FROM wedding WHERE id=201")) {
                assertTrue(r.next()); assertEquals("Old build",r.getString(1)); assertEquals(301,r.getLong(2));
            }
            try (ResultSet r = st.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE version IN ('58','64','65','66') AND success")) {
                assertTrue(r.next()); assertEquals(4,r.getInt(1));
            }
        }
    }

    @Test void upgradesPopulatedV1WithoutChangingHistoricalReceipts() throws SQLException {
        String schema="legacy_"+UUID.randomUUID().toString().replace("-","");
        String url=System.getenv("DB_URL"), user=System.getenv("DB_USER"), password=System.getenv("DB_PASSWORD");
        Flyway.configure().dataSource(url,user,password).schemas(schema).target("1").load().migrate();
        try(Connection c=DriverManager.getConnection(url,user,password); Statement st=c.createStatement()) {
            c.setSchema(schema);
            st.execute("INSERT INTO app_user(id,email,display_name,password_hash,role) VALUES(101,'legacy@example.test','Legacy','fixture','CLIENT')");
            st.execute("INSERT INTO wedding(id,owner_id,name,bride,groom,venue,event_date,fx,status) VALUES(201,101,'Legacy','A','B','Hall',current_date,4000,'COMPLETED')");
            st.execute("INSERT INTO guest(id,event_id,name,side) VALUES(301,201,'Guest','SHARED')");
            st.execute("INSERT INTO gift(id,event_id,guest_id,giver_name,side,created_by,request_key) VALUES(401,201,301,'Guest','SHARED',101,gen_random_uuid())");
            st.execute("INSERT INTO audit_log(event_id,actor_id,action,detail) VALUES(201,101,'LEGACY_SAMPLE','Known original note')");
            st.execute("INSERT INTO gift_item(event_id,gift_id,description) VALUES(201,401,'Family vase')");
            st.execute("INSERT INTO payment(id,event_id,gift_id,method,currency,amount,fx,status,reference) VALUES(501,201,401,'BANK','KHR',100000,4000,'CONFIRMED','legacy')");
            st.execute("INSERT INTO ledger_entry(event_id,payment_id,currency,amount,fx,kind) VALUES(201,501,'KHR',100000,4000,'RECEIPT')");
            Flyway.configure().dataSource(url,user,password).schemas(schema).load().migrate();
            try(ResultSet r=st.executeQuery("""
                    SELECT w.status,ws.owner_id,g.archived,t.khr,t.equivalent FROM wedding w
                    JOIN workspace ws ON w.workspace_id=ws.id JOIN guest g ON g.event_id=w.id
                    JOIN event_financial_totals t ON t.event_id=w.id WHERE g.id=301 AND w.id=201
                    """)) {
                assertTrue(r.next()); assertEquals("COMPLETED",r.getString(1));assertEquals(101,r.getLong(2));
                assertFalse(r.getBoolean(3));assertEquals(100000,r.getInt(4));assertEquals("25.00",r.getString(5));
            }
            try(ResultSet snapshot=st.executeQuery("SELECT origin,khr,usd_equivalent,reviewed_by FROM event_final_report WHERE event_id=201")) {
                assertTrue(snapshot.next());assertEquals("LEGACY",snapshot.getString(1));assertEquals(100000,snapshot.getInt(2));
                assertEquals("25.00",snapshot.getString(3));assertNull(snapshot.getObject(4));
            }
            try(ResultSet historical=st.executeQuery("SELECT detail,target_id,outcome,correlation_id,before_state,after_state,change_reason FROM audit_log WHERE action='LEGACY_SAMPLE'")){
                assertTrue(historical.next());assertEquals("Known original note",historical.getString(1));
                for(int column=2;column<=7;column++) assertNull(historical.getObject(column));
            }
            try(ResultSet item=st.executeQuery("SELECT i.description,i.unit,i.valuation_source,c.fallback FROM gift_item i JOIN event_item_category c ON c.id=i.item_category_id WHERE i.gift_id=401")){
                assertTrue(item.next());assertEquals("Family vase",item.getString(1));assertEquals("COUNT",item.getString(2));
                assertNull(item.getString(3));assertTrue(item.getBoolean(4));
            }
            try(ResultSet receipt=st.executeQuery("SELECT version,khr FROM gift_receipt WHERE gift_id=401")) {
                assertTrue(receipt.next());assertEquals(1,receipt.getInt(1));assertEquals(100000,receipt.getInt(2));
            }
        }
    }
}
