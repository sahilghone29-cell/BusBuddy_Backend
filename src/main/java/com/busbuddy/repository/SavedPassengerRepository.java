package com.busbuddy.repository;

import com.busbuddy.entity.SavedPassenger;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SavedPassengerRepository extends JpaRepository<SavedPassenger, UUID> {
    List<SavedPassenger> findByUserIdOrderByCreatedAtDesc(UUID userId);
    Optional<SavedPassenger> findByIdAndUserId(UUID id, UUID userId);
}
