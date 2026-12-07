package com.dairyfarm.repository;

import com.dairyfarm.model.RefreshSession;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshSession> findByTokenHashAndRevokedAtIsNullAndExpiresAtAfter(String tokenHash, Instant now);

    @Query("select distinct s from RefreshSession s join fetch s.user u left join fetch u.roles "
            + "where s.uuid = :uuid and s.revokedAt is null and s.expiresAt > :now")
    Optional<RefreshSession> findActiveSession(@Param("uuid") UUID uuid, @Param("now") Instant now);

    @Query("select s from RefreshSession s where s.uuid = :uuid and s.user.username = :username")
    Optional<RefreshSession> findForLogout(@Param("uuid") UUID uuid, @Param("username") String username);
}
