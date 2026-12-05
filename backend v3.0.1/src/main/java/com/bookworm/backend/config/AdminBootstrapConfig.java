package com.bookworm.backend.config;

import com.bookworm.backend.entity.User;
import com.bookworm.backend.entity.UserRole;
import com.bookworm.backend.repository.UserRepository;
import com.bookworm.backend.repository.UserRoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.util.StringUtils;

/**
 * Seeds the initial ADMIN account from ADMIN_EMAIL/ADMIN_PASSWORD when those
 * variables are set and the account does not already exist. Subsequent role
 * changes are handled by UserAdminService.
 */
@Configuration
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapConfig {

    private static final String ADMIN_ROLE = "ADMIN";

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordEncoder passwordEncoder;

    @Bean
    public CommandLineRunner seedAdmin(
            @Value("${ADMIN_EMAIL:}") String adminEmail,
            @Value("${ADMIN_PASSWORD:}") String adminPassword) {
        return args -> {
            if (!StringUtils.hasText(adminEmail) || !StringUtils.hasText(adminPassword)) {
                return;
            }
            if (userRepository.existsByEmail(adminEmail)) {
                return;
            }

            UserRole adminRole = userRoleRepository.findByRoleName(ADMIN_ROLE)
                    .orElseGet(() -> userRoleRepository.save(UserRole.builder().roleName(ADMIN_ROLE).build()));

            userRepository.save(User.builder()
                    .fullName("Admin")
                    .email(adminEmail)
                    .passwordHash(passwordEncoder.encode(adminPassword))
                    .role(adminRole)
                    .build());

            log.info("Seeded initial ADMIN account for {}", adminEmail);
        };
    }
}
