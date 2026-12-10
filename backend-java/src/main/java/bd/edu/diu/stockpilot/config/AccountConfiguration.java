package bd.edu.diu.stockpilot.config;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.repository.UserRepository;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

@Configuration
public class AccountConfiguration {
    @Bean public bd.edu.diu.stockpilot.security.JdbcAccountDetailsService accountDetails(UserRepository repository) {
        return new bd.edu.diu.stockpilot.security.JdbcAccountDetailsService(repository);
    }
    @Bean public PasswordEncoder passwordEncoder() {
        // Argon2id: random 16-byte salt, 32-byte output, 19 MiB, two iterations, one lane.
        return new Argon2PasswordEncoder(16,32,1,19456,2);
    }
    @Bean public AccountService accountService(UserRepository repository,UserFactory factory,PasswordEncoder passwords,
                                               TransactionTemplate transactions,Clock clock,Environment environment) {
        return new AccountService(repository,factory,passwords,transactions,clock,
                environment.getProperty("stockpilot.bootstrap.enabled",Boolean.class,false));
    }
}

