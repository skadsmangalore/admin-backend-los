package com.los.branchResponse;
import java.util.List;
public record BranchPageResponse(List<BranchResponse> items, int page, int pageSize, long totalItems, int totalPages) { }
