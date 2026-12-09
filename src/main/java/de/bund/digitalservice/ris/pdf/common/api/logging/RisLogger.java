package de.bund.digitalservice.ris.pdf.common.api.logging;

import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import org.slf4j.Logger;
import org.slf4j.event.Level;
import org.slf4j.spi.LoggingEventBuilder;

/**
 * Custom SLF4J logger wrapper that automatically binds domain-specific structured metadata (e.g.,
 * {@link LoggingKeys#LOG_IDENTIFIER}) to outgoing log messages.
 */
public class RisLogger {
  private final Logger delegate;

  /** Constructs a new logger wrapper delegating to an SLF4J {@link Logger}. */
  public RisLogger(Logger delegate) {
    this.delegate = delegate;
  }

  /**
   * Begins a fluent logging event at {@link Level#INFO} with the given log identifier.
   *
   * @param logIdentifier structured identifier attached to the event
   * @return builder for adding event metadata and logging the message
   */
  public EventBuilder atInfo(String logIdentifier) {
    return atLevel(Level.INFO, logIdentifier);
  }

  /**
   * Begins a fluent logging event at {@link Level#DEBUG} with the given log identifier.
   *
   * @param logIdentifier structured identifier attached to the event
   * @return builder for adding event metadata and logging the message
   */
  public EventBuilder atDebug(String logIdentifier) {
    return atLevel(Level.DEBUG, logIdentifier);
  }

  public boolean isDebugEnabled() {
    return delegate.isDebugEnabled();
  }

  /**
   * Begins a fluent logging event at {@link Level#WARN} with the given log identifier.
   *
   * @param logIdentifier structured identifier attached to the event
   * @return builder for adding event metadata and logging the message
   */
  public EventBuilder atWarn(String logIdentifier) {
    return atLevel(Level.WARN, logIdentifier);
  }

  /**
   * Begins a fluent logging event at {@link Level#ERROR} with the given log identifier.
   *
   * @param logIdentifier structured identifier attached to the event
   * @return builder for adding event metadata and logging the message
   */
  public EventBuilder atError(String logIdentifier) {
    return atLevel(Level.ERROR, logIdentifier);
  }

  /**
   * Begins a fluent logging event at the specified logging level with the given log identifier.
   *
   * @param level severity of the event
   * @param logIdentifier structured identifier attached to the event
   * @return builder for adding event metadata and logging the message
   */
  public EventBuilder atLevel(Level level, String logIdentifier) {
    LoggingEventBuilder builder =
        delegate.atLevel(level).addKeyValue(LoggingKeys.LOG_IDENTIFIER, logIdentifier);
    return new EventBuilder(builder);
  }

  /**
   * Fluent builder wrapper around SLF4J's {@link LoggingEventBuilder} to streamline context
   * metadata and parameter handling.
   */
  public static class EventBuilder {
    private LoggingEventBuilder builder;

    /** Constructs an event builder wrapping the target SLF4J builder instance. */
    public EventBuilder(LoggingEventBuilder builder) {
      this.builder = builder;
    }

    /**
     * Adds an argument for log message placeholder substitution (`{}`) without adding it as value
     * for a key-value pair.
     *
     * @param argument value substituted into a message placeholder
     * @return this builder for further configuration
     */
    public EventBuilder addArgument(Object argument) {
      this.builder = this.builder.addArgument(argument);
      return this;
    }

    /**
     * Adds a key-value pair to structured logging metadata (MDC) AND passes the value as an
     * argument for log message placeholder substitution (`{}`).
     *
     * @param key structured metadata key
     * @param value metadata value and message argument
     * @return this builder for further configuration
     */
    public EventBuilder addMdcArgument(String key, Object value) {
      this.builder = this.builder.addKeyValue(key, value).addArgument(value);
      return this;
    }

    /**
     * Adds a key-value pair purely as structured logging metadata (MDC) without passing it as a
     * message parameter.
     *
     * @param key structured metadata key
     * @param value metadata value
     * @return this builder for further configuration
     */
    public EventBuilder addKeyValue(String key, Object value) {
      this.builder = this.builder.addKeyValue(key, value);
      return this;
    }

    /**
     * Attaches an exception cause to the log entry and adds the exception's message as a template
     * parameter.
     *
     * @param exception cause to attach and whose message is added as an argument
     * @return this builder for further configuration
     */
    public EventBuilder setCauseArgument(Exception exception) {
      this.builder = this.builder.addArgument(exception.getMessage());
      this.builder = this.builder.setCause(exception);
      return this;
    }

    /**
     * Attaches an exception cause to the log entry without adding the message as a template
     * parameter.
     *
     * @param exception cause to attach to the log entry
     * @return this builder for further configuration
     */
    public EventBuilder setCause(Exception exception) {
      this.builder = this.builder.setCause(exception);
      return this;
    }

    /**
     * Finalizes and logs the message.
     *
     * @param message log message template, including any `{}` placeholders
     */
    public void log(String message) {
      this.builder.log(message);
    }
  }
}
