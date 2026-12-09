package com.notclassic.security.infrastructure;

import com.notclassic.security.domain.UserIdentity;
import com.notclassic.security.domain.UserIdentity.Provider;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserIdentityRepository extends JpaRepository<UserIdentity, Long> {

    @EntityGraph(attributePaths = "user")
    Optional<UserIdentity> findByProviderAndSubject(Provider provider, String subject);
}
