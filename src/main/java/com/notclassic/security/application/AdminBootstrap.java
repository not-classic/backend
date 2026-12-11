package com.notclassic.security.application;

import com.notclassic.security.domain.AppUser;
import com.notclassic.security.domain.Role;
import com.notclassic.security.infrastructure.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Compte administrateur de production, tiré de l'environnement (ADMIN_EMAIL, ADMIN_PASSWORD).
 * S'exécute après Flyway et AVANT l'ouverture du port HTTP : le compte de démonstration, dont le mot de passe est
 * public dans le dépôt, n'est jamais utilisable en ligne, même si les données de démo sont chargées.
 */
@Component
@Profile("prod")
public class AdminBootstrap implements SmartInitializingSingleton {

    static final String DEMO_ADMIN = "admin@notclassic.local";
    static final int MIN_PASSWORD_LENGTH = 12;
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final String email;
    private final String password;
    private final boolean training;

    public AdminBootstrap(AppUserRepository users, PasswordEncoder encoder, TransactionTemplate tx,
                          @Value("${notclassic.admin.email:}") String email,
                          @Value("${notclassic.admin.password:}") String password,
                          @Value("${spring.context.exit:}") String contextExit) {
        this.users = users;
        this.encoder = encoder;
        this.tx = tx;
        this.email = AppUser.normalizeEmail(email);
        this.password = password;
        // Construction de l'image Docker (archive CDS) : le contexte démarre sans base de données
        this.training = !contextExit.isBlank();
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (!training) {
            tx.executeWithoutResult(status -> apply());
        }
    }

    void apply() {
        users.findByEmailIgnoreCase(DEMO_ADMIN).filter(AppUser::isEnabled).ifPresent(demo -> {
            demo.setEnabled(false);
            demo.setPasswordHash(null);
            users.save(demo);
            log.info("Demo administrator disabled");
        });
        if (email.isBlank() && password.isBlank()) {
            log.warn("ADMIN_EMAIL / ADMIN_PASSWORD not set: no administrator is provisioned");
            return;
        }
        if (email.isBlank() || DEMO_ADMIN.equals(email) || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("ADMIN_EMAIL must be a real address and ADMIN_PASSWORD at least "
                    + MIN_PASSWORD_LENGTH + " characters long");
        }
        AppUser admin = users.findByEmailIgnoreCase(email).orElseGet(() -> AppUser.newCustomer(email, null));
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        // L'environnement fait foi : changer ADMIN_PASSWORD puis redéployer renouvelle le mot de passe
        if (admin.getPasswordHash() == null || !encoder.matches(password, admin.getPasswordHash())) {
            admin.setPasswordHash(encoder.encode(password));
        }
        users.save(admin);
        log.info("Administrator account ready");
    }
}
