package com.arengineering.migrationcompanion.rules;

/**
 * Builds the copy-paste-ready corrected snippet for a finding, so the
 * developer never has to ask: the card already carries the fix.
 */
public final class SnippetFactory {

    private SnippetFactory() {
    }

    public static String forFinding(String ruleId, String line) {
        String trimmed = line.trim();
        return switch (ruleId) {
            case "javax-persistence", "javax-servlet", "javax-validation",
                 "javax-annotation", "javax-transaction", "javax-jms" ->
                    trimmed.replace("javax.", "jakarta.");
            case "ant-matchers" -> trimmed.replace(".antMatchers(", ".requestMatchers(");
            case "authorize-requests" -> trimmed.replace(".authorizeRequests(", ".authorizeHttpRequests(");
            case "csrf-chain-style" -> trimmed.replace(".csrf().disable()", ".csrf(csrf -> csrf.disable())");
            case "enable-global-method-security" -> "@EnableMethodSecurity";
            case "websecurity-adapter" -> """
                    @Bean
                    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
                        http
                            .authorizeHttpRequests(auth -> auth
                                .requestMatchers("/public/**").permitAll()
                                .anyRequest().authenticated())
                            .httpBasic(Customizer.withDefaults());
                        return http.build();
                    }""";
            case "spring-factories" -> """
                    # Create this file instead:
                    # META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
                    # with one fully-qualified auto-configuration class per line, e.g.
                    com.example.MyAutoConfiguration""";
            case "prop-spring-redis" -> trimmed.replace("spring.redis.", "spring.data.redis.");
            case "prop-spring-datasource-init" -> """
                    spring:
                      sql:
                        init:
                          mode: always
                          schema-locations: classpath:schema.sql
                          data-locations: classpath:data.sql""";
            case "java-version-old" -> "<java.version>21</java.version>";
            case "boot2-parent" -> """
                    <parent>
                        <groupId>org.springframework.boot</groupId>
                        <artifactId>spring-boot-starter-parent</artifactId>
                        <version>3.3.5</version>
                    </parent>""";
            case "springfox" -> """
                    <dependency>
                        <groupId>org.springdoc</groupId>
                        <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
                        <version>2.6.0</version>
                    </dependency>""";
            case "junit4" -> trimmed
                    .replace("org.junit.Test", "org.junit.jupiter.api.Test")
                    .replace("org.junit.Before;", "org.junit.jupiter.api.BeforeEach;")
                    .replace("org.junit.After;", "org.junit.jupiter.api.AfterEach;")
                    .replace("org.junit.Assert", "org.junit.jupiter.api.Assertions");
            case "runwith" -> "@ExtendWith(SpringExtension.class)";
            case "mockito-runner" -> "@ExtendWith(MockitoExtension.class)";
            case "mock-bean" -> trimmed.replace("@MockBean", "@MockitoBean")
                    + "\n// import org.springframework.test.context.bean.override.mockito.MockitoBean;";
            default -> "";
        };
    }
}
