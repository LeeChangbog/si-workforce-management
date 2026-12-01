package kr.ac.dbdesign.workforce.security;

import java.nio.charset.StandardCharsets;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Profile("demo-login")
class DemoLoginBootstrap {

    @Bean
    ApplicationRunner enableDemoLogin(JdbcTemplate jdbc, PasswordEncoder encoder, Environment environment) {
        return args -> {
            String password = environment.getProperty("WORKFORCE_DEMO_PASSWORD", "");
            if (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Set WORKFORCE_DEMO_PASSWORD to 12 or more characters and at most 72 UTF-8 bytes.");
            }
            // Only enable the seeded demo account, once. Never reset a provisioned password at startup.
            jdbc.update("""
                    UPDATE employee SET password_hash = ?
                    WHERE employee_id = 'DEMO081'
                      AND login_id = 'demo081'
                      AND resident_no = 'DEMO-NO-ID-81'
                      AND password_hash = 'DEMO-LOGIN-DISABLED'
                      AND EXISTS (SELECT 1 FROM employee_role r
                                  WHERE r.employee_id = employee.employee_id AND r.role_id = 'MANAGEMENT')
                    """, encoder.encode(password));
        };
    }
}
