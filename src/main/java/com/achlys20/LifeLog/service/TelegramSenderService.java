package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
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
    //   "keep:<entryId>"            — confirm the classifier's guess as-is
    //   "switch:<entryId>:<DOMAIN>" — override to a different domain
    //   "cancel:<entryId>"          — discard the pending entry entirely
    public void sendGuessConfirm(Long chatId, UUID entryId, Domain guessedDomain, String originalText) {
        String preview = originalText.length() > 60 ? originalText.substring(0, 60) + "..." : originalText;

        List<List<Map<String, String>>> keyboard = List.of(
                List.of(button("✅ Keep: " + guessedDomain, "keep:" + entryId)),
                List.of(
                        button("💰 Expense", "switch:" + entryId + ":EXPENSE"),
                        button("📓 Journal", "switch:" + entryId + ":JOURNAL")
                ),
                List.of(
                        button("💼 Job", "switch:" + entryId + ":JOB"),
                        button("📝 Note", "switch:" + entryId + ":NOTE")
                ),
                List.of(button("🚫 Cancel", "cancel:" + entryId))
        );

        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", "Looks like: " + guessedDomain + "\n\"" + preview + "\"\nConfirm or pick a different one:",
                "reply_markup", Map.of("inline_keyboard", keyboard)
        );

        restClient.post().uri("/sendMessage").body(body).retrieve().toBodilessEntity();
    }

    // Follow-up prompt shown right after a domain is confirmed/switched — asks
    // the user to optionally bump importance away from the NORMAL default.
    // Deliberately NOT something the classifier guesses (see the note in
    // IngestService about why) — always the same 3-button choice every time.
    // callback_data: "importance:<entryId>:<TIER>"
    public void sendImportancePrompt(Long chatId, UUID entryId, Domain confirmedDomain) {
        List<List<Map<String, String>>> keyboard = List.of(
                List.of(
                        button("🔴 High", "importance:" + entryId + ":HIGH"),
                        button("🟡 Normal", "importance:" + entryId + ":NORMAL"),
                        button("⚪ Low", "importance:" + entryId + ":LOW")
                )
        );

        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", "✅ Confirmed as " + confirmedDomain + "\nSet importance (default: Normal):",
                "reply_markup", Map.of("inline_keyboard", keyboard)
        );

        restClient.post().uri("/sendMessage").body(body).retrieve().toBodilessEntity();
    }

    public void sendDeleteCandidates(Long chatId, List<Entry> candidates) {
        List<List<Map<String, String>>> keyboard = new ArrayList<>();

        for (Entry entry : candidates) {
            String preview = entry.getRawText().length() > 40
                    ? entry.getRawText().substring(0, 40) + "..."
                    : entry.getRawText();
            String label = "[" + entry.getDomain() + "] " + preview;
            keyboard.add(List.of(button(label, "delsearch:" + entry.getId())));
        }
        keyboard.add(List.of(button("🚫 None of these", "delcancel")));

        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", "Found " + candidates.size() + " match(es). Tap one to delete it:",
                "reply_markup", Map.of("inline_keyboard", keyboard)
        );

        restClient.post().uri("/sendMessage").body(body).retrieve().toBodilessEntity();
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