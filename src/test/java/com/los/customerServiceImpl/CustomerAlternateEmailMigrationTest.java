package com.los.customerServiceImpl;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CustomerAlternateEmailMigrationTest {
    @Test
    void migrationAddsOptionalColumnAndPersistsAlternateEmail() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:alternateEmail;MODE=Oracle;DB_CLOSE_DELAY=-1");
             var statement = connection.createStatement();
             var migration = getClass().getResourceAsStream("/db/migration/V38__customer_alternate_email.sql")) {
            statement.execute("CREATE TABLE LOS_CUSTOMERS (ID VARCHAR2(30 CHAR) PRIMARY KEY)");
            statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
            statement.execute("INSERT INTO LOS_CUSTOMERS (ID) VALUES ('OLD')");
            statement.execute("INSERT INTO LOS_CUSTOMERS (ID, ALTERNATE_EMAIL) VALUES ('NEW', 'alternate@example.com')");
            try (var rows = statement.executeQuery("SELECT ALTERNATE_EMAIL FROM LOS_CUSTOMERS WHERE ID = 'NEW'")) {
                rows.next();
                assertEquals("alternate@example.com", rows.getString(1));
            }
        }
    }
}
