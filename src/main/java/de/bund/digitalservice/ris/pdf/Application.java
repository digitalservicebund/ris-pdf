package de.bund.digitalservice.ris.pdf;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Bootstraps the RIS PDF Spring Boot service. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class Application {
  /**
   * Starts the application context and keeps the PDF service running.
   *
   * @param args command-line arguments passed to Spring Boot
   */
  public static void main(String[] args) {
    SpringApplication.run(Application.class, args);
  }
}
