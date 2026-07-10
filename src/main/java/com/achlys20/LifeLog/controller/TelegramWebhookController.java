package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.service.DeleteService;
import com.achlys20.LifeLog.service.EditService;
import com.achlys20.LifeLog.service.IngestService;
import com.achlys20.LifeLog.service.ListService;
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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/webhook")
public class TelegramWebhookController {

    private static final Logger log = LoggerFactory.getLogger(TelegramWebhookController.class);

    private final IngestService ingestService;
    private final DeleteService deleteService;
    private final ListService listService;
    private final EditService editService;
    private final TelegramSenderService telegramSenderService;
    private final Long allowedChatId;

    public TelegramWebhookController(
            IngestService ingestService,
            DeleteService deleteService,
            ListService listService,
            EditService editService,
            TelegramSenderService telegramSenderService,
            @Value("${telegram.allowed-chat-id}") Long allowedChatId
    ) {
        this.ingestService = ingestService;
        this.deleteService = deleteService;
        this.listService = listService;
        this.editService = editService;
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

        String text = message.getText().trim();
        Long telegramMessageId = (long) message.getMessageId();

        if (text.startsWith("/delete ")) {
            deleteService.searchAndPresent(chatId, text.substring("/delete ".length()).trim());
        } else if (text.startsWith("/list ") || text.equals("/list")) {
            handleListCommand(chatId, text);
        } else if (text.startsWith("/status ")) {
            handleStatusCommand(chatId, text);
        } else if (text.startsWith("/edit ")) {
            handleEditCommand(chatId, text);
        } else {
            // No leading slash — falls through to the normal classify-and-confirm flow.
            ingestService.processIncomingMessage(chatId, text, telegramMessageId);
        }
    }

    // "/list expense 5" or "/list job" (count defaults to 5)
    private void handleListCommand(Long chatId, String text) {
        String[] parts = text.split("\\s+");
        if (parts.length < 2) {
            telegramSenderService.sendMessage(chatId, "Usage: /list <domain> [count]");
            return;
        }
        String domain = parts[1];
        int count = 5;
        if (parts.length >= 3) {
            try {
                count = Integer.parseInt(parts[2]);
            } catch (NumberFormatException ignored) { /* keep default */ }
        }
        listService.listRecent(chatId, domain, count);
    }

    // "/status Andela interview" — last word is the status, everything between
    // "/status " and the last word is the search term.
    private void handleStatusCommand(Long chatId, String text) {
        String rest = text.substring("/status ".length()).trim();
        int lastSpace = rest.lastIndexOf(' ');
        if (lastSpace == -1) {
            telegramSenderService.sendMessage(chatId, "Usage: /status <search terms> <newstatus>");
            return;
        }
        String searchTerm = rest.substring(0, lastSpace).trim();
        String newStatus = rest.substring(lastSpace + 1).trim();
        editService.updateJobStatus(chatId, searchTerm, newStatus);
    }

    // "/edit Cafe Neo :: category=Transport,amount=5500"
    private void handleEditCommand(Long chatId, String text) {
        String rest = text.substring("/edit ".length());
        String[] halves = rest.split("::", 2);
        if (halves.length != 2) {
            telegramSenderService.sendMessage(chatId, "Usage: /edit <search> :: field=value,field2=value2");
            return;
        }
        String searchTerm = halves[0].trim();
        Map<String, String> updates = new LinkedHashMap<>();
        for (String pair : halves[1].trim().split(",")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                updates.put(kv[0].trim().toLowerCase(), kv[1].trim());
            }
        }
        if (updates.isEmpty()) {
            telegramSenderService.sendMessage(chatId, "No valid field=value pairs found after '::'.");
            return;
        }
        editService.editMostRecentMatch(chatId, searchTerm, updates);
    }

    private void handleCallback(CallbackQuery callbackQuery) {
        Long chatId = callbackQuery.getMessage().getChatId();
        if (!chatId.equals(allowedChatId)) {
            log.warn("Rejected callback from unauthorized chat_id {}", chatId);
            return;
        }

        telegramSenderService.answerCallbackQuery(callbackQuery.getId());

        String data = callbackQuery.getData();
        String[] parts = data.split(":");

        try {
            switch (parts[0]) {
                case "keep" -> ingestService.confirmGuess(UUID.fromString(parts[1]), chatId);
                case "switch" -> ingestService.switchDomain(UUID.fromString(parts[1]), Domain.valueOf(parts[2]), chatId);
                case "cancel" -> ingestService.cancelEntry(UUID.fromString(parts[1]), chatId);
                case "delsearch" -> deleteService.deleteEntry(UUID.fromString(parts[1]), chatId);
                case "delcancel" -> telegramSenderService.sendMessage(chatId, "Cancelled — nothing deleted.");
                default -> log.warn("Unrecognized callback action '{}'", parts[0]);
            }
        } catch (Exception e) {
            log.error("Failed to parse/process callback data '{}': {}", data, e.getMessage());
        }
    }
}