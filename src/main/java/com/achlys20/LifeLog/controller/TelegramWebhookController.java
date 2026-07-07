package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.service.NoteDetailService;
import com.achlys20.LifeLog.service.TelegramSenderService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.Message;

@RestController
@RequestMapping("/webhook")
public class TelegramWebhookController {
    private final NoteDetailService noteDetailService;
    private final TelegramSenderService telegramSenderService;
    private final Long allowedChatId;

    public TelegramWebhookController(
            NoteDetailService noteDetailService,
            TelegramSenderService telegramSenderService,
            @Value("${telegram.allowed-chat-id}") Long allowedChatId) {

        this.noteDetailService = noteDetailService;
        this.telegramSenderService = telegramSenderService;
        this.allowedChatId = allowedChatId;
    }


    @PostMapping("/telegram")
    public ResponseEntity<Void> handleUpdate(@RequestBody Update update) {
        if (update.hasMessage() && update.getMessage().getText() != null) {
            Message message = update.getMessage();
            Long chatId = message.getChatId();

            if (!chatId.equals(allowedChatId)) {
                return ResponseEntity.status(403).build();
            }

            String text = message.getText();
            Long telegramMessageId = (long) message.getMessageId();

            Entry saved = noteDetailService.saveAsNote(text, telegramMessageId);

            telegramSenderService.sendMessage(chatId, "✅ Logged as Note: \"" + truncate(text) + "\"");
        }
        return ResponseEntity.ok().build();
    }

    private String truncate(String text) {
        return text.length() > 40 ? text.substring(0, 40) + "..." : text;
    }
}
