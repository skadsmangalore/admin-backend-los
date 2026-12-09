package com.los.customerResponse;

import java.util.List;

public record CustomerImportResponse(int importedCount, List<CustomerResponse> imported, List<SkippedRow> skipped) {
  public record SkippedRow(int row, String reason) { }
}