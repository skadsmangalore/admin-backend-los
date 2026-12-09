package com.los.customerResponse;
import java.util.List;
public record CustomerPageResponse(List<CustomerResponse> items, int page, int pageSize, long totalItems, int totalPages) { }
