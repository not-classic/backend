package com.notclassic.studio.infrastructure;

import com.notclassic.studio.domain.Customization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomizationRepository extends JpaRepository<Customization, UUID> {

    Optional<Customization> findByShareToken(String shareToken);

    List<Customization> findAllByUserIdAndSavedTrueOrderByCreatedAtDesc(Long userId);
}
