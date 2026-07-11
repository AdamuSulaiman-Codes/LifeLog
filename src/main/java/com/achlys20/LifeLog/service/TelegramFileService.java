package com.achlys20.LifeLog.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;

@Service
public class TelegramFileService {

    private final RestClient restClient;
    private final String botToken;
    private final ObjectMapper objectMapper;

    // No baseUrl on this RestClient — each call below builds a full absolute URL,
    // because the two Telegram endpoints we need live under different path
    // prefixes (/bot<token>/... vs /file/bot<token>/...), not a shared base.
    public TelegramFileService(@Value("${telegram.bot-token}") String botToken, ObjectMapper objectMapper) {
        this.botToken = botToken;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.create();
    }

    public byte[] downloadFile(String fileId) {
        try {
            // Step 1: file_id isn't a URL — ask Telegram where the file actually lives
            String getFileUrl = "https://api.telegram.org/bot" + botToken + "/getFile?file_id=" + fileId;
            String getFileResponse = restClient.get().uri(URI.create(getFileUrl)).retrieve().body(String.class);

            JsonNode root = objectMapper.readTree(getFileResponse);
            String filePath = root.path("result").path("file_path").asText();

            // Step 2: now download the actual bytes from that path.
            // Built as a plain string, not a URI template variable — file_path
            // contains slashes (e.g. "photos/file_1.jpg"), and template
            // substitution would URL-encode those slashes as %2F, breaking the URL.
            String downloadUrl = "https://api.telegram.org/file/bot" + botToken + "/" + filePath;
            return restClient.get().uri(URI.create(downloadUrl)).retrieve().body(byte[].class);

        } catch (Exception e) {
            throw new IllegalStateException("Failed to download Telegram file " + fileId + ": " + e.getMessage(), e);
        }
    }
}