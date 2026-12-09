package com.los.audit;

import java.io.IOException;
import java.io.Writer;

public final class AuditCsv {
    private AuditCsv() {}

    public static String cell(Object value) {
        String text = value == null ? "" : value.toString().replaceAll("\\r\\n|[\\r\\n]", " ");
        if (text.stripLeading().matches("^[=+@-].*")) text = "'" + text;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    public static void row(Writer writer, Object... values) throws IOException {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) writer.write(',');
            writer.write(cell(values[i]));
        }
        writer.write("\r\n");
    }

    public static void record(Writer writer, AuditRecord r) throws IOException {
        row(writer, r.recordType(), r.portalName(), r.auditReference(), r.actorId(), r.actorName(),
                r.actorRole(), r.customerId(), r.customerName(), r.accountNumber(), r.moduleName(),
                r.actionName(), r.httpMethod(), r.requestPath(), r.status(), r.statusCode(),
                r.ipAddress(), r.userAgent(), r.remarks(), r.createdAt());
    }
}
