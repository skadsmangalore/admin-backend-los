package com.los.documentMaster;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import java.sql.DriverManager;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DocumentCodeMigrationTest {
    @Test void seedsEachCounterFromExistingCodesWithoutReadingOtherValues() throws Exception {
        try(var connection=DriverManager.getConnection("jdbc:h2:mem:document_code_migration;MODE=Oracle;DB_CLOSE_DELAY=-1")) {
            try(var statement=connection.createStatement()) {
                statement.execute("CREATE TABLE LOS_DOCUMENT_MASTER (DOCUMENT_CODE VARCHAR(60))");
                statement.execute("INSERT INTO LOS_DOCUMENT_MASTER VALUES ('KYC00009'),('kyc00012'),('KYCwrong'),('LEG00005'),('FIN00003'),('SEC00007'),('OTHER')");
            }
            var dataSource=new SingleConnectionDataSource(connection,true);
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V39__document_code_counters.sql")).execute(dataSource);
            try(var statement=connection.createStatement();var rows=statement.executeQuery("SELECT CODE_PREFIX,LAST_NUMBER FROM LOS_DOCUMENT_CODE_COUNTER")) {
                var actual=new java.util.HashMap<String,Integer>();
                while(rows.next())actual.put(rows.getString(1),rows.getInt(2));
                assertEquals(java.util.Map.of("KYC",12,"LEG",5,"FIN",3,"SEC",7,"OTH",0),actual);
            }
        }
    }
}
