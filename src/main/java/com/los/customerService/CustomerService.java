package com.los.customerService;

import com.los.customerRequest.*;
import com.los.customerResponse.*;
import java.time.LocalDate;
import org.springframework.web.multipart.MultipartFile;

public interface CustomerService {
  CustomerPageResponse search(int page, int pageSize, String search, String searchField, String type, String source, String kycStatus, String activeStatus, LocalDate registeredFrom, LocalDate registeredTo, String sortBy, String sortDirection);
  CustomerResponse getById(String id);
  CustomerIdentityAvailabilityResponse checkIdentityAvailability(CustomerIdentityAvailabilityRequest request);
  CustomerResponse create(CustomerCreateRequest request, String actor);
  CustomerResponse update(String id, CustomerUpdateRequest request, String actor);
  CustomerResponse transferBranch(String id, String branchId, String actor);
  CustomerResponse advanceKycStatus(String id, String actor);
  CustomerResponse addActivity(String id, AddActivityRequest request, String actor);
  CustomerImportResponse importCsv(MultipartFile file, String actor);
  byte[] exportCsv(String search, String searchField, String type, String source, String kycStatus, String activeStatus, LocalDate registeredFrom, LocalDate registeredTo);
}
