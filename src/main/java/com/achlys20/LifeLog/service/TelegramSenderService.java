package com.achlys20.LifeLog.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TelegramSenderService {

    private final RestClient restClient;

    public TelegramSenderService(@Value("${telegram.bot-token}") String botToken) {
        this.restClient = RestClient.builder()
                .baseUrl("https://api.telegram.org/bot" + botToken)
                .build();
    }

    public void sendMessage(Long chatId, String text) {
        restClient.post()
                .uri("/sendMessage")
                .body(Map.of("chat_id", chatId, "text", text))
                .retrieve()
                .toBodilessEntity();
    }

    // callback_data formats:
    //   "confirm:<entryId>:<DOMAIN>" — user picked a domain
    //   "cancel:<entryId>"           — user wants to discard the entry entirely
    // Both get parsed apart in the webhook controller's callback_query handler.
    public void sendInlineConfirm(Long chatId, UUID entryId, String originalText) {
        String preview = originalText.length() > 60 ? originalText.substring(0, 60) + "..." : originalText;

        List<List<Map<String, String>>> keyboard = List.of(
                List.of(
                        button("💰 Expense", "confirm:" + entryId + ":EXPENSE"),
                        button("📓 Journal", "confirm:" + entryId + ":JOURNAL")
                ),
                List.of(
                        button("💼 Job", "confirm:" + entryId + ":JOB"),
                        button("📝 Note", "confirm:" + entryId + ":NOTE")
                ),
                List.of(
                        button("🚫 Cancel", "cancel:" + entryId)
                )
        );

        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", "Not sure how to classify this:\n\"" + preview + "\"\nWhich is it?",
                "reply_markup", Map.of("inline_keyboard", keyboard)
        );

        restClient.post()
                .uri("/sendMessage")
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private Map<String, String> button(String label, String callbackData) {
        return Map.of("text", label, "callback_data", callbackData);
    }

    public void answerCallbackQuery(String callbackQueryId) {
        restClient.post()
                .uri("/answerCallbackQuery")
                .body(Map.of("callback_query_id", callbackQueryId))
                .retrieve()
                .toBodilessEntity();
    }
}