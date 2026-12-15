package com.arc_e_tect.book.sedr.referencemfa;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Reference MFA: the MFE Adapter framework with nothing added.
 *
 * <p>The application consumes the framework as any MFA does: through its
 * Spring Boot auto-configuration, configured in {@code application.yml}.
 * It lives outside the framework's packages on purpose, so that it gets
 * nothing through component scanning.
 * It is used to run the framework locally and by blue-needle's real-mode
 * smoke test.
 */
@SpringBootApplication
public class ReferenceMfaApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReferenceMfaApplication.class, args);
    }
}
