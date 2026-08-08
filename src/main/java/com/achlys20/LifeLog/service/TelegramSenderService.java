package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.JobStatus;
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

    // Domain switch options: Expense swapped out for Practice, matching the
    // domain scrap/add from this session.
    public void sendGuessConfirm(Long chatId, UUID entryId, Domain guessedDomain, String originalText) {
        String preview = originalText.length() > 60 ? originalText.substring(0, 60) + "..." : originalText;

        List<List<Map<String, String>>> keyboard = List.of(
                List.of(button("✅ Keep: " + guessedDomain, "keep:" + entryId)),
                List.of(
                        button("📓 Journal", "switch:" + entryId + ":JOURNAL"),
                        button("💼 Job", "switch:" + entryId + ":JOB")
                ),
                List.of(
                        button("📝 Note", "switch:" + entryId + ":NOTE"),
                        button("🧩 Practice", "switch:" + entryId + ":PRACTICE")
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

    // Shown instead of the importance prompt when a PRACTICE message is a
    // REVIEW of an already-tracked problem (not the first solve). This is
    // what actually drives the spaced-repetition math — see PracticeService.applyReview.
    // callback_data: "difficulty:<entryId>:EASY" or "difficulty:<entryId>:STRUGGLED"
    public void sendDifficultyPrompt(Long chatId, UUID entryId, String problemName) {
        List<List<Map<String, String>>> keyboard = List.of(
                List.of(
                        button("😎 Easy", "difficulty:" + entryId + ":EASY"),
                        button("😓 Struggled", "difficulty:" + entryId + ":STRUGGLED")
                )
        );

        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", "How did \"" + problemName + "\" go this time?",
                "reply_markup", Map.of("inline_keyboard", keyboard)
        );

        restClient.post().uri("/sendMessage").body(body).retrieve().toBodilessEntity();
    }

    public void sendDeleteCandidates(Long chatId, List<Entry> candidates) {        List<List<Map<String, String>>> keyboard = new ArrayList<>();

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

    // Sent by the email monitor when it auto-moves a job. Includes an Undo button
    // so a misclassified email is one tap to fix.
    // callback_data: "undo:<entryId>:<OLD_STATUS>" and "jobok:<entryId>"
    public void sendAutoStatusChange(Long chatId, UUID entryId, String company, String role, JobStatus oldStatus, JobStatus newStatus, String emailSubject) {
        String subject = emailSubject != null && emailSubject.length() > 70
                ? emailSubject.substring(0, 70) + "..."
                : emailSubject;

        List<List<Map<String, String>>> keyboard = List.of(
                List.of(
                        button("↩️ Undo", "undo:" + entryId + ":" + oldStatus),
                        button("✅ Looks right", "jobok:" + entryId)
                )
        );

        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", "📧 Job status auto-updated\n\n"
                        + company + (role != null && !role.isBlank() ? " — " + role : "") + "\n"
                        + oldStatus + " → " + newStatus + "\n\n"
                        + "Source email: \"" + subject + "\"",
                "reply_markup", Map.of("inline_keyboard", keyboard)
        );

        restClient.post().uri("/sendMessage").body(body).retrieve().toBodilessEntity();
    }

    // Email mentioned a company with no matching logged application. Offer to add it.
    // callback_data: "addjob:<company>:<role>:<status>" and "ignorejob:<company>"
    public void sendUnknownCompanyPrompt(Long chatId, String company, String role, String status) {
        String roleText = role != null && !role.isBlank() ? " (" + role + ")" : "";
        String statusText = status != null && !status.isBlank()
                ? " status: " + status.toUpperCase() : "";

        // Telegram caps callback_data at 64 bytes; company+role+status must all fit.
        // The full values still show in the message text — only the button payload
        // gets truncated.
        String safeCompany = sanitizeCallbackValue(company, 25);
        String safeRole = sanitizeCallbackValue(role, 18);
        String safeStatus = sanitizeCallbackValue(status, 10);

        List<List<Map<String, String>>> keyboard = List.of(
                List.of(
                        button("✅ Add it", "addjob:" + safeCompany + ":" + safeRole + ":" + safeStatus),
                        button("🚫 Ignore", "ignorejob:" + safeCompany)
                )
        );

        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", "📧 Got an email about " + company + roleText + ", but no matching job is logged.\n"
                        + "Add it?" + statusText,
                "reply_markup", Map.of("inline_keyboard", keyboard)
        );

        restClient.post().uri("/sendMessage").body(body).retrieve().toBodilessEntity();
    }

    // callback_data is split on ':' and capped at 64 bytes by Telegram — strip
    // colons and clamp the length so company/role can't break the parsing.
    private String sanitizeCallbackValue(String value, int maxLen) {
        if (value == null) return "-";
        String cleaned = value.replace(':', '-').trim();
        return cleaned.length() > maxLen ? cleaned.substring(0, maxLen) : cleaned;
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