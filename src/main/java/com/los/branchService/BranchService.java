package com.los.branchService;
import com.los.branchRequest.*;
import com.los.branchResponse.*;
public interface BranchService {
    BranchPageResponse search(int page, int pageSize, String search, String type, String status);
    BranchResponse getById(Long id); BranchResponse create(BranchCreateRequest request);
    BranchResponse update(Long id, BranchUpdateRequest request); void delete(Long id); BranchResponse setStatus(Long id, String status);
}
