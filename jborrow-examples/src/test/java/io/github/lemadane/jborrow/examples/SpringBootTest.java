package io.github.lemadane.jborrow.examples;

import io.github.lemadane.jborrow.annotations.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SpringBootTest {
    @SpringBootApplication(proxyBeanMethods = false)
    static class Application {
        @Bean NameService nameService() { return new NameService(); }
    }
    static class NameService {
        public String name() {
            @Owned Value value = new Value("Lemuel");
            @Borrowed Value reader = value;
            return reader.name();
        }
    }
    static final class Value {
        final String name;
        Value(String name) { this.name = name; }
        @ReadOnly String name() { return name; }
    }
    @Test void bootServiceCanUseVerifiedLocalOwnership() {
        try(var context = SpringApplication.run(Application.class,
            "--spring.main.web-application-type=none", "--spring.main.banner-mode=off")) {
            assertEquals("Lemuel", context.getBean(NameService.class).name());
        }
    }
}
