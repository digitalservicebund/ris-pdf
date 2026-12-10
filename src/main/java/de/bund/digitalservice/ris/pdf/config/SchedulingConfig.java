package de.bund.digitalservice.ris.pdf.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables the scheduled scanner and publisher; can be switched off, for example in tests. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
    name = "ris.pdf.scheduling-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class SchedulingConfig {}
