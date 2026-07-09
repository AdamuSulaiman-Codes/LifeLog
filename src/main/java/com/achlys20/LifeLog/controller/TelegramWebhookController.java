package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.service.IngestService;
import com.achlys20.LifeLog.service.TelegramSenderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.UUID;

@RestController
@RequestMapping("/webhook")
public class TelegramWebhookController {

    private static final Logger log = LoggerFactory.getLogger(TelegramWebhookController.class);

    private final IngestService ingestService;
    private final TelegramSenderService telegramSenderService;
    private final Long allowedChatId;

    public TelegramWebhookController(
            IngestService ingestService,
            TelegramSenderService telegramSenderService,
            @Value("${telegram.allowed-chat-id}") Long allowedChatId
    ) {
        this.ingestService = ingestService;
        this.telegramSenderService = telegramSenderService;
        this.allowedChatId = allowedChatId;
    }

    @PostMapping("/telegram")
    public ResponseEntity<Void> handleUpdate(@RequestBody Update update) {
        if (update.hasMessage() && update.getMessage().getText() != null) {
            handleTextMessage(update.getMessage());
        } else if (update.hasCallbackQuery()) {
            handleCallback(update.getCallbackQuery());
        }
        return ResponseEntity.ok().build();
    }

    private void handleTextMessage(Message message) {
        Long chatId = message.getChatId();
        if (!chatId.equals(allowedChatId)) {
            log.warn("Rejected message from unauthorized chat_id {}", chatId);
            return;
        }

        String text = message.getText();
        Long telegramMessageId = (long) message.getMessageId();

        ingestService.processIncomingMessage(chatId, text, telegramMessageId);
    }

    private void handleCallback(CallbackQuery callbackQuery) {
        Long chatId = callbackQuery.getMessage().getChatId();
        if (!chatId.equals(allowedChatId)) {
            log.warn("Rejected callback from unauthorized chat_id {}", chatId);
            return;
        }

        // Answer first, regardless of what happens below — otherwise the button
        // spinner hangs on the user's phone even if parsing fails after this.
        telegramSenderService.answerCallbackQuery(callbackQuery.getId());

        String data = callbackQuery.getData(); // "confirm:<id>:<DOMAIN>" or "cancel:<id>"
        String[] parts = data.split(":");

        try {
            switch (parts[0]) {
                case "confirm" -> {
                    UUID entryId = UUID.fromString(parts[1]);
                    Domain domain = Domain.valueOf(parts[2]);
                    ingestService.confirmClassification(entryId, domain, chatId);
                }
                case "cancel" -> {
                    UUID entryId = UUID.fromString(parts[1]);
                    ingestService.cancelEntry(entryId, chatId);
                }
                default -> log.warn("Unrecognized callback action '{}'", parts[0]);
            }
        } catch (Exception e) {
            log.error("Failed to parse/process callback data '{}': {}", data, e.getMessage());
        }
    }
}