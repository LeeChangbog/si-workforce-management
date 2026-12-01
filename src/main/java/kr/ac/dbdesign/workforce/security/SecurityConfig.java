package kr.ac.dbdesign.workforce.security;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.jdbc.JdbcDaoImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class SecurityConfig implements WebMvcConfigurer {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService employeeUsers(DataSource dataSource) {
        JdbcDaoImpl employees = new JdbcDaoImpl();
        employees.setDataSource(dataSource);
        employees.setUsersByUsernameQuery("""
                SELECT login_id, password_hash,
                       CASE WHEN password_hash LIKE '$2a$%'
                                 OR password_hash LIKE '$2b$%'
                                 OR password_hash LIKE '$2y$%' THEN TRUE ELSE FALSE END
                FROM employee WHERE login_id = ?
                """);
        employees.setAuthoritiesByUsernameQuery("""
                SELECT e.login_id, 'ROLE_' || r.role_id
                FROM employee e
                JOIN employee_role r ON r.employee_id = e.employee_id
                WHERE e.login_id = ? AND r.granted_on <= CURRENT_DATE
                """);
        return employees;
    }

    @Bean
    SecurityFilterChain routes(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/css/**", "/actuator/health", "/error").permitAll()
                        .requestMatchers("/scenarios/**").hasRole("MANAGEMENT")
                        .anyRequest().denyAll())
                .formLogin(form -> form.loginPage("/login").permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
                .build();
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/login").setViewName("login");
    }
}
