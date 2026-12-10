package cn.edu.hdu.express.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;

@Configuration
public class CredentialConfig {
    @Bean
    PasswordEncoder passwordEncoder(@Value("${express.argon2.memory-kib}") int memory,
                                    @Value("${express.argon2.iterations}") int iterations) {
        if (memory < 19456 || iterations < 2) throw new IllegalStateException("Argon2参数低于项目最小值");
        return new Argon2PasswordEncoder(16, 32, 1, memory, iterations);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
