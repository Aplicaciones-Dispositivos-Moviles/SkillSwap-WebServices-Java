package com.innovify.skillswap.credentialverification.infrastructure.persistence.jpa.repositories;

import com.innovify.skillswap.credentialverification.domain.model.aggregates.Certificate;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data access to the "certificates" table. Only {@link CertificateRepositoryAdapter} uses it. */
public interface CertificateJpaRepository extends JpaRepository<Certificate, Integer> {

    List<Certificate> findByOwnerIdOrderByCreatedAtDescIdDesc(int ownerId);

    Optional<Certificate> findByOwnerIdAndFileHash(int ownerId, String fileHash);

    boolean existsByOwnerIdNotAndCertificateNumber(int ownerId, String certificateNumber);

    boolean existsByOwnerIdNotAndVerificationCode(int ownerId, String verificationCode);

    boolean existsByOwnerIdNotAndFileHash(int ownerId, String fileHash);

    List<Certificate> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);

    // A null number or code never matches: "=" with null is never true.
    @Query("""
            SELECT c FROM Certificate c
            WHERE c.ownerId <> :ownerId AND c.id <> :certificateId
              AND (c.fileHash = :fileHash
                   OR c.certificateNumber = :certificateNumber
                   OR c.verificationCode = :verificationCode)
            ORDER BY c.createdAt ASC, c.id ASC
            """)
    List<Certificate> findMatches(@Param("ownerId") int ownerId, @Param("certificateId") int certificateId,
                                  @Param("fileHash") String fileHash,
                                  @Param("certificateNumber") String certificateNumber,
                                  @Param("verificationCode") String verificationCode, Pageable pageable);
}
