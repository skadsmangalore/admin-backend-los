package com.los.customerRepository;

import com.los.customerEntity.Customer;
import com.los.customerException.CustomerIdCounterUnavailableException;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
import jakarta.persistence.LockModeType;

public interface CustomerRepository extends JpaRepository<Customer, String>, JpaSpecificationExecutor<Customer> {
    interface FolderDetails { String getId(); String getDisplayName(); }
    @Query("select c.id as id, c.displayName as displayName from Customer c where c.id in :ids")
    java.util.List<FolderDetails> findFolderDetails(@Param("ids") java.util.Collection<String> ids);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Customer c WHERE c.id = :customerId")
    Optional<Customer> findByIdForDocumentUpdate(@Param("customerId") String customerId);
    boolean existsByPanIgnoreCase(String pan);
    Optional<Customer> findByPanIgnoreCase(String pan);
    boolean existsByAadhaar(String aadhaar);
    boolean existsByAadhaarAndIdNot(String aadhaar, String id);
    boolean existsByMobile(String mobile);
    boolean existsByMobileAndIdNot(String mobile, String id);
    @Query(value = "SELECT COUNT(*) FROM LOS_CUSTOMERS WHERE UPPER(TRIM(MEMBER_ID)) = UPPER(TRIM(:memberId))", nativeQuery = true)
    long countByNormalizedMemberId(@Param("memberId") String memberId);

    @Query(value = "SELECT COUNT(*) FROM LOS_CUSTOMERS WHERE UPPER(TRIM(MEMBER_ID)) = UPPER(TRIM(:memberId)) AND ID <> :excludedId", nativeQuery = true)
    long countByNormalizedMemberIdExcluding(@Param("memberId") String memberId, @Param("excludedId") String excludedId);

    @Query(value = "SELECT COUNT(*) FROM LOS_CUSTOMERS WHERE UPPER(TRIM(MEMBERSHIP_NUMBER)) = UPPER(TRIM(:membershipNumber))", nativeQuery = true)
    long countByNormalizedMembershipNumber(@Param("membershipNumber") String membershipNumber);

    @Query(value = "SELECT COUNT(*) FROM LOS_CUSTOMERS WHERE UPPER(TRIM(MEMBERSHIP_NUMBER)) = UPPER(TRIM(:membershipNumber)) AND ID <> :excludedId", nativeQuery = true)
    long countByNormalizedMembershipNumberExcluding(@Param("membershipNumber") String membershipNumber, @Param("excludedId") String excludedId);

    @SuppressWarnings("SqlNoDataSourceInspection")
    @Query(value = "SELECT LAST_NUMBER FROM LOS_CUSTOMER_ID_COUNTER WHERE ID = 1 FOR UPDATE", nativeQuery = true)
    Long lockCustomerNumber();

    @SuppressWarnings("SqlNoDataSourceInspection")
    @Modifying
    @Query(value = "UPDATE LOS_CUSTOMER_ID_COUNTER SET LAST_NUMBER = :number WHERE ID = 1", nativeQuery = true)
    int updateCustomerNumber(@Param("number") long number);

    @SuppressWarnings("SqlNoDataSourceInspection")
    @Query(value = "SELECT (SELECT COUNT(*) FROM LOS_KYC_CASE WHERE CUSTOMER_ID = :customerId) "
            + "+ (SELECT COUNT(*) FROM LOS_CUSTOMER_DOCUMENT WHERE CUSTOMER_ID = :customerId) FROM DUAL", nativeQuery = true)
    long countHistoricalReferences(@Param("customerId") String customerId);

    @Transactional(propagation = Propagation.MANDATORY)
    default long nextCustomerNumber() {
        Long lastNumber = lockCustomerNumber();
        if (lastNumber == null) {
            throw new CustomerIdCounterUnavailableException("Customer ID counter is not initialized");
        }
        long nextNumber = Math.addExact(lastNumber, 1);
        while (existsById("C" + String.format("%06d", nextNumber))
                || countHistoricalReferences("C" + String.format("%06d", nextNumber)) > 0) {
            nextNumber = Math.addExact(nextNumber, 1);
        }
        if (updateCustomerNumber(nextNumber) != 1) {
            throw new CustomerIdCounterUnavailableException("Customer ID counter could not be updated");
        }
        return nextNumber;
    }
}
