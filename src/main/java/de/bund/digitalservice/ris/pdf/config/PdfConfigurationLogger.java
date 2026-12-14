package de.bund.digitalservice.ris.pdf.config;

import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Logs the applied PDF configuration after the application has started. */
@Component
@CustomLog
@RequiredArgsConstructor
public class PdfConfigurationLogger {

  private final PdfProperties properties;

  /** Logs configured values with credentials redacted. */
  @EventListener(ApplicationReadyEvent.class)
  public void logAppliedConfiguration() {
    log.atInfo("config.pdf-configuration.applied")
        .addKeyValue("configuration", properties.toString())
        .log("Applied RIS PDF configuration.");
  }
}
