package br.rafapilates.service;

import br.rafapilates.config.RafaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReminderScheduler {
  private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);
  private final RafaProperties properties;
  private final MessageService messages;

  public ReminderScheduler(RafaProperties properties, MessageService messages) {
    this.properties = properties;
    this.messages = messages;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void onReady() {
    if (!properties.isRemindersEnabled()) {
      return;
    }
    Thread.startVirtualThread(
        () -> {
          try {
            Thread.sleep(4000);
            tick();
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
          }
        });
  }

  @Scheduled(fixedDelay = 15 * 60 * 1000, initialDelay = 15 * 60 * 1000)
  public void scheduled() {
    if (properties.isRemindersEnabled()) {
      tick();
    }
  }

  private void tick() {
    try {
      MessageService.ReminderSummary summary = messages.runFeeReminders();
      log.info(
          "Lembretes de mensalidade: {} considerado(s), {} enviado(s), {} falha(s), {} já enviado(s).",
          summary.considered(),
          summary.sent(),
          summary.failed(),
          summary.skipped());
    } catch (Exception error) {
      log.error("Falha ao processar lembretes de mensalidade", error);
    }
    try {
      MessageService.ReminderSummary summary = messages.runAppointmentReminders();
      log.info(
          "Lembretes de horário: {} considerado(s), {} enviado(s), {} falha(s), {} já enviado(s).",
          summary.considered(),
          summary.sent(),
          summary.failed(),
          summary.skipped());
    } catch (Exception error) {
      log.error("Falha ao processar lembretes de horário", error);
    }
  }
}
