package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Importance;
import com.achlys20.LifeLog.service.DeleteService;
import com.achlys20.LifeLog.service.EditService;
import com.achlys20.LifeLog.service.EmailIngestService;
import com.achlys20.LifeLog.service.IngestService;
import com.achlys20.LifeLog.service.JobService;
import com.achlys20.LifeLog.service.ListService;
import com.achlys20.LifeLog.service.PracticeService;
import com.achlys20.LifeLog.service.TelegramSenderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Document;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.PhotoSize;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.LinkedHashMap;
import java.util.List;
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
    private final PracticeService practiceService;
    private final TelegramSenderService telegramSenderService;
    private final EmailIngestService emailIngestService;
    private final JobService jobService;
    private final Long allowedChatId;
    private final String webhookSecretToken;

    public TelegramWebhookController(
            IngestService ingestService,
            DeleteService deleteService,
            ListService listService,
            EditService editService,
            PracticeService practiceService,
            TelegramSenderService telegramSenderService,
            EmailIngestService emailIngestService,
            JobService jobService,
            @Value("${telegram.allowed-chat-id}") Long allowedChatId,
            @Value("${telegram.webhook-secret-token:}") String webhookSecretToken
    ) {
        this.ingestService = ingestService;
        this.deleteService = deleteService;
        this.listService = listService;
        this.editService = editService;
        this.practiceService = practiceService;
        this.telegramSenderService = telegramSenderService;
        this.emailIngestService = emailIngestService;
        this.jobService = jobService;
        this.allowedChatId = allowedChatId;
        this.webhookSecretToken = webhookSecretToken;
    }

    @PostMapping("/telegram")
    public ResponseEntity<Void> handleUpdate(
            @RequestBody Update update,
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secretToken
    ) {
        // Telegram signs every webhook call with the secret token we registered in
        // setWebhook. Reject anything that doesn't match, so random bots and probes
        // can't hit our processing pipeline. Skipped when the secret isn't configured.
        if (webhookSecretToken != null && !webhookSecretToken.isBlank()
                && !webhookSecretToken.equals(secretToken)) {
            log.warn("Rejected webhook call with invalid/missing secret token");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (update.hasMessage()) {
            Message message = update.getMessage();
            if (!message.getChatId().equals(allowedChatId)) {
                log.warn("Rejected message from unauthorized chat_id {}", message.getChatId());
                return ResponseEntity.ok().build();
            }

            if (message.hasPhoto()) {
                handlePhoto(message);
            } else if (message.getDocument() != null) {
                handleDocument(message);
            } else if (message.getText() != null) {
                handleTextMessage(message);
            }
        } else if (update.hasCallbackQuery()) {
            handleCallback(update.getCallbackQuery());
        }
        return ResponseEntity.ok().build();
    }

    private void handlePhoto(Message message) {
        List<PhotoSize> sizes = message.getPhoto();
        PhotoSize largest = sizes.get(sizes.size() - 1);
        ingestService.processIncomingAttachment(message.getChatId(), largest.getFileId(), message.getCaption(), (long) message.getMessageId());
    }

    private void handleDocument(Message message) {
        Document doc = message.getDocument();
        ingestService.processIncomingAttachment(message.getChatId(), doc.getFileId(), message.getCaption(), (long) message.getMessageId());
    }

    private void handleTextMessage(Message message) {
        Long chatId = message.getChatId();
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
        } else if (text.startsWith("/track ")) {
            handleTrackCommand(chatId, text);
        } else if (text.equals("/due")) {
            telegramSenderService.sendMessage(chatId, practiceService.listDue());
        } else {
            ingestService.processIncomingMessage(chatId, text, telegramMessageId);
        }
    }

    // "/track start Blind 75" or "/track list"
    private void handleTrackCommand(Long chatId, String text) {
        String rest = text.substring("/track ".length()).trim();
        if (rest.startsWith("start ")) {
            String name = rest.substring("start ".length()).trim();
            String started = practiceService.startTrack(name);
            telegramSenderService.sendMessage(chatId, "✅ Active track set to: " + started);
        } else if (rest.equals("list")) {
            telegramSenderService.sendMessage(chatId, practiceService.listTracks());
        } else {
            telegramSenderService.sendMessage(chatId, "Usage: /track start <name>  or  /track list");
        }
    }

    private void handleListCommand(Long chatId, String text) {
        String[] parts = text.split("\\s+");
        if (parts.length < 2) {
            telegramSenderService.sendMessage(chatId, "Usage: /list <domain> [count]");
            return;
        }
        String domain = parts[1];
        int count = 5;
        if (parts.length >= 3) {
            try { count = Integer.parseInt(parts[2]); } catch (NumberFormatException ignored) { }
        }
        listService.listRecent(chatId, domain, count);
    }

    private void handleStatusCommand(Long chatId, String text) {
        String rest = text.substring("/status ".length()).trim();
        int lastSpace = rest.lastIndexOf(' ');
        if (lastSpace == -1) {
            telegramSenderService.sendMessage(chatId, "Usage: /status <search terms> <newstatus>");
            return;
        }
        editService.updateJobStatus(chatId, rest.substring(0, lastSpace).trim(), rest.substring(lastSpace + 1).trim());
    }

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
            if (kv.length == 2) updates.put(kv[0].trim().toLowerCase(), kv[1].trim());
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
                case "importance" -> ingestService.setImportance(UUID.fromString(parts[1]), Importance.valueOf(parts[2]), chatId);
                case "difficulty" -> ingestService.applyPracticeDifficulty(UUID.fromString(parts[1]), parts[2].equals("STRUGGLED"), chatId);
                case "delsearch" -> deleteService.deleteEntry(UUID.fromString(parts[1]), chatId);
                case "delcancel" -> telegramSenderService.sendMessage(chatId, "Cancelled — nothing deleted.");
                case "undo" -> {
                    boolean ok = jobService.updateStatus(UUID.fromString(parts[1]), parts[2]);
                    telegramSenderService.sendMessage(chatId,
                            ok ? "↩️ Status reverted to " + parts[2] : "Couldn't revert — entry not found.");
                }
                case "jobok" -> { /* nothing to do — the tap itself is the confirmation */ }
                case "addjob" -> emailIngestService.addJobFromEmail(
                        chatId,
                        parts.length > 1 ? parts[1] : "Unknown",
                        parts.length > 2 && !parts[2].equals("-") ? parts[2] : "Unknown",
                        parts.length > 3 && !parts[3].equals("-") ? parts[3] : null
                );
                case "ignorejob" -> telegramSenderService.sendMessage(chatId, "Ok — ignoring that email.");
                default -> log.warn("Unrecognized callback action '{}'", parts[0]);
            }
        } catch (Exception e) {
            log.error("Failed to parse/process callback data '{}': {}", data, e.getMessage());
        }
    }
}