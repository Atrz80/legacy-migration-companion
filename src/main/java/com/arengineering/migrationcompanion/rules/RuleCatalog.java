package com.arengineering.migrationcompanion.rules;

import static com.arengineering.migrationcompanion.rules.Finding.Severity.BLOCKER;
import static com.arengineering.migrationcompanion.rules.Finding.Severity.INFO;
import static com.arengineering.migrationcompanion.rules.Finding.Severity.WARNING;

import java.util.List;

/**
 * Spring Boot 2 -> 3 and Java 8/11 -> 17/21 migration rules.
 * Each rule states the breakage and the concrete next step, the way a
 * colleague sitting next to you would.
 */
public final class RuleCatalog {

    public static final String JAKARTA = "Jakarta namespace";
    public static final String SECURITY = "Spring Security 6";
    public static final String BOOT3 = "Spring Boot 3 platform";
    public static final String PROPERTIES = "Renamed properties";
    public static final String DEPENDENCIES = "Dependencies";
    public static final String JAVA = "Java version";
    public static final String TESTS = "Tests";

    private RuleCatalog() {
    }

    public static List<MigrationRule> all() {
        return List.of(
            // ---- Jakarta namespace -------------------------------------------------
            MigrationRule.of("javax-persistence", JAKARTA, BLOCKER,
                "import\\s+javax\\.persistence\\.",
                "Spring Boot 3 / Hibernate 6 use jakarta.persistence. javax.persistence will not compile against the new stack.",
                "Replace javax.persistence with jakarta.persistence (IDE global replace is safe here)."),
            MigrationRule.of("javax-servlet", JAKARTA, BLOCKER,
                "import\\s+javax\\.servlet\\.",
                "Servlet API moved to jakarta.servlet in Tomcat 10 / Boot 3.",
                "Replace javax.servlet with jakarta.servlet everywhere, including filters and listeners."),
            MigrationRule.of("javax-validation", JAKARTA, BLOCKER,
                "import\\s+javax\\.validation\\.",
                "Bean Validation moved to jakarta.validation.",
                "Replace javax.validation with jakarta.validation; check @Valid imports too."),
            MigrationRule.of("javax-annotation", JAKARTA, BLOCKER,
                "import\\s+javax\\.annotation\\.(PostConstruct|PreDestroy|Resource)",
                "@PostConstruct/@PreDestroy/@Resource moved to jakarta.annotation.",
                "Replace javax.annotation with jakarta.annotation for these three annotations."),
            MigrationRule.of("javax-transaction", JAKARTA, BLOCKER,
                "import\\s+javax\\.transaction\\.",
                "JTA moved to jakarta.transaction. Note: Spring's own @Transactional stays in org.springframework.",
                "Replace javax.transaction with jakarta.transaction where it is the JTA API."),
            MigrationRule.of("javax-jms", JAKARTA, BLOCKER,
                "import\\s+javax\\.jms\\.",
                "JMS moved to jakarta.jms; your broker client must be a Jakarta-compatible version too.",
                "Replace javax.jms with jakarta.jms and bump the broker client."),

            // ---- Spring Security 6 -------------------------------------------------
            MigrationRule.of("websecurity-adapter", SECURITY, BLOCKER,
                "extends\\s+WebSecurityConfigurerAdapter",
                "WebSecurityConfigurerAdapter was removed in Spring Security 6. This class will not compile.",
                "Expose a SecurityFilterChain @Bean and configure HttpSecurity there; move configure(AuthenticationManagerBuilder) to an AuthenticationManager/UserDetailsService bean."),
            MigrationRule.of("enable-global-method-security", SECURITY, BLOCKER,
                "@EnableGlobalMethodSecurity",
                "@EnableGlobalMethodSecurity was removed; method security is opt-in differently now.",
                "Replace with @EnableMethodSecurity (prePostEnabled is on by default)."),
            MigrationRule.of("ant-matchers", SECURITY, BLOCKER,
                "\\.antMatchers\\s*\\(",
                "antMatchers() was removed in Spring Security 6 in favour of requestMatchers().",
                "Rename antMatchers to requestMatchers; patterns are now MVC/path-pattern based, re-check wildcards."),
            MigrationRule.of("authorize-requests", SECURITY, WARNING,
                "\\.authorizeRequests\\s*\\(",
                "authorizeRequests() is deprecated/removed in the lambda DSL era; behaviour differs subtly from authorizeHttpRequests().",
                "Migrate to authorizeHttpRequests with the lambda DSL and re-test every rule."),
            MigrationRule.of("csrf-chain-style", SECURITY, INFO,
                "\\.csrf\\(\\)\\s*\\.disable\\(\\)",
                "Old chained DSL still compiles in places but is deprecated; mixing styles hides mistakes.",
                "Prefer csrf(csrf -> csrf.disable()) lambda style, and only disable CSRF for stateless APIs on purpose."),

            // ---- Spring Boot 3 platform --------------------------------------------
            MigrationRule.of("spring-factories", BOOT3, BLOCKER,
                "EnableAutoConfiguration\\s*=",
                "spring.factories auto-configuration registration was removed in Boot 3; this entry is silently ignored.",
                "Move the class list to META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports, one FQCN per line."),
            MigrationRule.ofPath("boot3->4", "mock-bean", BOOT3, WARNING,
                "@MockBean\\b",
                "@MockBean is deprecated in Boot 3.4+ in favour of @MockitoBean; it will be removed.",
                "Replace @MockBean with @MockitoBean (org.springframework.test.context.bean.override.mockito)."),
            MigrationRule.of("boot2-parent", DEPENDENCIES, BLOCKER,
                "<artifactId>spring-boot-starter-parent</artifactId>\\s*\\R?\\s*<version>2\\.",
                "Still on a Spring Boot 2 parent. Everything else is preparation until this moves.",
                "Bump the parent to 3.3.x only after Jakarta/Security findings are cleared, then compile and fix fallout."),
            MigrationRule.of("springfox", DEPENDENCIES, BLOCKER,
                "springfox",
                "Springfox is unmaintained and does not work on Boot 3 / Spring Framework 6.",
                "Replace Springfox with springdoc-openapi (org.springdoc:springdoc-openapi-starter-webmvc-ui)."),
            MigrationRule.of("hystrix", DEPENDENCIES, WARNING,
                "hystrix|HystrixCommand",
                "Netflix Hystrix is end-of-life and incompatible with the Boot 3 stack.",
                "Migrate circuit breakers to Resilience4j."),
            MigrationRule.of("zuul", DEPENDENCIES, WARNING,
                "spring-cloud-starter-netflix-zuul|@EnableZuulProxy",
                "Zuul 1 is end-of-life and removed from Spring Cloud.",
                "Migrate the gateway to Spring Cloud Gateway."),
            MigrationRule.of("log4j1", DEPENDENCIES, BLOCKER,
                "<artifactId>log4j</artifactId>",
                "Log4j 1.x is end-of-life with known vulnerabilities and clashes with Boot 3 logging.",
                "Remove log4j 1.x; use Logback via spring-boot-starter-logging (the default)."),
            MigrationRule.of("javax-dependency", DEPENDENCIES, WARNING,
                "<artifactId>(javax\\.|javaee-api|javax\\.servlet-api)",
                "A javax/Java EE dependency in the build will fight the Jakarta stack at runtime.",
                "Swap for the jakarta.* equivalent artifact or drop it if Boot already brings it."),

            // ---- Renamed properties --------------------------------------------------
            MigrationRule.of("prop-spring-redis", PROPERTIES, WARNING,
                "^\\s*spring\\.redis\\.",
                "spring.redis.* was renamed; Boot 3 ignores the old keys, so Redis silently falls back to defaults.",
                "Rename spring.redis.* to spring.data.redis.*."),
            MigrationRule.of("prop-spring-datasource-init", PROPERTIES, WARNING,
                "^\\s*spring\\.datasource\\.(schema|data|initialization-mode)\\b",
                "Datasource init properties moved under spring.sql.init in Boot 2.5+/3.",
                "Use spring.sql.init.schema-locations / data-locations / mode."),
            MigrationRule.of("prop-management-metrics", PROPERTIES, INFO,
                "^\\s*management\\.metrics\\.export\\.",
                "Metrics export properties were restructured (management.otlp/management.prometheus...).",
                "Check the Boot 3 property migration guide for your exporter and rename accordingly."),
            MigrationRule.of("prop-spring-jpa-open-in-view", PROPERTIES, INFO,
                "^\\s*spring\\.jpa\\.open-in-view\\s*[:=]\\s*true",
                "Open-in-view still defaults to true but is a known foot-gun; migrations are the moment to decide.",
                "Set spring.jpa.open-in-view=false unless you consciously rely on it, and fix lazy-loading fallout in tests."),

            // ---- Java version --------------------------------------------------------
            MigrationRule.ofPath("java->17", "java-version-old", JAVA, BLOCKER,
                "<java\\.version>(1\\.8|8|11)</java\\.version>|<maven\\.compiler\\.(source|target)>(1\\.8|8|11)</",
                "Spring Boot 3 needs Java 17 minimum; this build still targets an old JDK.",
                "Set java.version to 17 (or 21) and build with that JDK before bumping Boot."),
            MigrationRule.ofPath("java->17", "sun-internal", JAVA, BLOCKER,
                "import\\s+(sun\\.|com\\.sun\\.)",
                "Internal JDK APIs are encapsulated since Java 16; this will fail at compile or runtime on 17/21.",
                "Replace with a supported API (java.lang.invoke, VarHandle, or the library's public API)."),
            MigrationRule.ofPath("java->17", "observable", JAVA, WARNING,
                "extends\\s+Observable|import\\s+java\\.util\\.Observable",
                "java.util.Observable is deprecated since Java 9 and a migration smell.",
                "Replace with java.beans.PropertyChangeSupport or a reactive stream."),
            MigrationRule.ofPath("java->17", "finalize", JAVA, WARNING,
                "protected\\s+void\\s+finalize\\s*\\(",
                "finalize() is deprecated for removal; on modern JDKs it may never run.",
                "Use try-with-resources / AutoCloseable, or java.lang.ref.Cleaner if you truly need cleanup."),
            MigrationRule.ofPath("java->17", "thread-stop", JAVA, BLOCKER,
                "\\.stop\\(\\)\\s*;.*//.*[Tt]hread|Thread\\.currentThread\\(\\)\\.stop",
                "Thread.stop() is removed/deprecated for removal and unsafe.",
                "Use interruption: thread.interrupt() and check the flag in the loop."),

            // ---- Tests ----------------------------------------------------------------
            MigrationRule.of("junit4", TESTS, WARNING,
                "import\\s+org\\.junit\\.(Test|Before|After|Assert);",
                "JUnit 4 imports: Boot 3 tests run on JUnit 5; vintage engine is not included by default.",
                "Migrate to org.junit.jupiter.api.* (@Test, @BeforeEach, Assertions)."),
            MigrationRule.of("runwith", TESTS, WARNING,
                "@RunWith\\s*\\(",
                "@RunWith is JUnit 4. Spring tests on Boot 3 use @ExtendWith(SpringExtension.class), usually via @SpringBootTest.",
                "Replace @RunWith(SpringRunner.class) with @ExtendWith(SpringExtension.class) or drop it if @SpringBootTest is present."),
            MigrationRule.of("mockito-runner", TESTS, WARNING,
                "MockitoJUnitRunner",
                "MockitoJUnitRunner is JUnit 4 era.",
                "Use @ExtendWith(MockitoExtension.class)."),
            MigrationRule.of("powermock", TESTS, BLOCKER,
                "powermock|PowerMock",
                "PowerMock does not work on modern JDKs / JUnit 5.",
                "Remove PowerMock; mock statics with Mockito's mockStatic instead."),
            // ---- Spring Boot 3 -> 4 (initial set, preview) --------------------------
            MigrationRule.ofPath("boot3->4", "spring-lang-nullable", BOOT3, WARNING,
                "import\\s+org\\.springframework\\.lang\\.(Nullable|NonNull)",
                "Spring Framework 7 moves nullability annotations to JSpecify; org.springframework.lang @Nullable/@NonNull are deprecated.",
                "Replace with org.jspecify.annotations.Nullable / @NonNull."),
            MigrationRule.ofPath("boot3->4", "jackson2", BOOT3, WARNING,
                "import\\s+com\\.fasterxml\\.jackson\\.",
                "Boot 4 moves to Jackson 3 (tools.jackson). Jackson 2 types still work via compatibility in places, but new code should not add more.",
                "Plan the move to tools.jackson.*; check custom serializers/deserializers first."),
            MigrationRule.ofPath("boot3->4", "rest-template", BOOT3, INFO,
                "\\bRestTemplate\\b",
                "RestTemplate is in maintenance mode; RestClient is the modern synchronous client.",
                "Migrate new calls to RestClient; keep RestTemplate only where interceptors force it."),
            MigrationRule.ofPath("boot3->4", "undertow", DEPENDENCIES, BLOCKER,
                "spring-boot-starter-undertow",
                "Undertow support was removed in Spring Boot 4.",
                "Switch the embedded server to Tomcat (default) or Jetty and re-test."),

            // ---- Java -> 21 ----------------------------------------------------------
            MigrationRule.ofPath("java->21", "stringbuffer", JAVA, INFO,
                "\\bStringBuffer\\b",
                "StringBuffer synchronizes every call; on modern JDKs StringBuilder is the default choice.",
                "Replace StringBuffer with StringBuilder unless the instance is genuinely shared across threads."),
            MigrationRule.ofPath("java->21", "legacy-date", JAVA, INFO,
                "import\\s+java\\.util\\.(Date|Calendar);|new\\s+SimpleDateFormat\\s*\\(",
                "java.util.Date/Calendar/SimpleDateFormat are legacy and SimpleDateFormat is not thread-safe.",
                "Migrate to java.time (Instant, LocalDateTime, DateTimeFormatter).")
        );
    }
}
