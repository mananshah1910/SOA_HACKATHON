package com.cravedash.auth.config;

import com.cravedash.auth.entity.Role;
import com.cravedash.auth.entity.User;
import com.cravedash.auth.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AuthDataSeeder {

    @Bean
    CommandLineRunner seedDefaultUsers(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            seedIfMissing(userRepository, passwordEncoder, "admin", "admin@cravedash.com",
                    "Admin@123", "CraveDash Admin", "+91-9000000001", Role.ADMIN);
            seedIfMissing(userRepository, passwordEncoder, "owner1", "owner1@cravedash.com",
                    "Owner@123", "Spice Route Owner", "+91-9000000002", Role.RESTAURANT_OWNER);
            seedIfMissing(userRepository, passwordEncoder, "customer1", "customer1@cravedash.com",
                    "Customer@123", "Aarav Sharma", "+91-9000000003", Role.CUSTOMER);
            seedIfMissing(userRepository, passwordEncoder, "driver1", "driver1@cravedash.com",
                    "Driver@123", "Vikram Fleet Partner", "+91-9000000004", Role.DELIVERY_AGENT);
        };
    }

    private void seedIfMissing(UserRepository repo, PasswordEncoder encoder, String username, String email,
                               String rawPassword, String fullName, String phone, Role role) {
        if (!repo.existsByUsername(username)) {
            User user = new User();
            user.setUsername(username);
            user.setEmail(email);
            user.setPasswordHash(encoder.encode(rawPassword));
            user.setFullName(fullName);
            user.setPhone(phone);
            user.setRole(role);
            user.setActive(true);
            repo.save(user);
        }
    }
}
