package com.pasteleriaPri.Pasteleria.repository;

import com.pasteleriaPri.Pasteleria.entity.Client;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Repository
public interface ClientRepository extends JpaRepository<Client, Long> {

    /**
     * Used by login and by the duplicate-registration guard. No @Query needed:
     * Spring Data derives the query from the method name, matching the "email"
     * field on Client.
     */
    Optional<Client> findByEmail(String email);

    Optional<Client> findByResetTokenHash(String resetTokenHash);

    /** Empty only when the account does not exist. */
    @Query("SELECT COALESCE(c.credentialsVersion, 0) FROM Client c WHERE c.idClient = :idClient")
    Optional<Integer> findCredentialsVersion(@Param("idClient") Long idClient);

    /** Replaces any previous link, unless one was requested less than 2 minutes ago. 0 = nothing changed. */
    default int issueResetToken(Long idClient, String tokenHash, Instant now) {
        return storeResetToken(idClient, tokenHash, now,
                now.plus(Duration.ofMinutes(30)), now.minus(Duration.ofMinutes(2)));
    }

    // The two updates check and write in one statement, so simultaneous requests cannot both win.
    // A bulk update bypasses loaded entities: flush so nothing pending is lost, clear so none stays stale.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Transactional
    @Query("""
            UPDATE Client c
            SET c.resetTokenHash = :tokenHash, c.resetExpiresAt = :expiresAt, c.resetRequestedAt = :now
            WHERE c.idClient = :idClient
              AND c.role = com.pasteleriaPri.Pasteleria.entity.ClientRole.CLIENT
              AND (c.resetRequestedAt IS NULL OR c.resetRequestedAt <= :requestedBefore)
            """)
    int storeResetToken(@Param("idClient") Long idClient,
                        @Param("tokenHash") String tokenHash,
                        @Param("now") Instant now,
                        @Param("expiresAt") Instant expiresAt,
                        @Param("requestedBefore") Instant requestedBefore);

    /** Changes the password and spends the link. 0 = the link is not valid (anymore). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Transactional
    @Query("""
            UPDATE Client c
            SET c.password = :encodedPassword, c.resetTokenHash = NULL, c.resetExpiresAt = NULL,
                c.credentialsVersion = COALESCE(c.credentialsVersion, 0) + 1
            WHERE c.idClient = :idClient
              AND c.role = com.pasteleriaPri.Pasteleria.entity.ClientRole.CLIENT
              AND c.resetTokenHash = :tokenHash
              AND c.resetExpiresAt > :now
            """)
    int consumeResetToken(@Param("idClient") Long idClient,
                          @Param("tokenHash") String tokenHash,
                          @Param("encodedPassword") String encodedPassword,
                          @Param("now") Instant now);
}
