package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.dto.ClassificationResult;
import com.achlys20.LifeLog.entity.Domain;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ClassificationService {

    private static final Logger log = LoggerFactory.getLogger(ClassificationService.class);

    // Matches the JSON contract from Backend_Build_Guide Section 4. If you change
    // this prompt, the parsing logic below has to change with it — they're coupled.
    private static final String SYSTEM_PROMPT = """
        You are a message classifier for a personal logging system. Given a user's raw text
        message, classify it into exactly one domain and extract structured fields.

        Return ONLY valid JSON, no markdown code fences, no explanation, matching this shape:
        {
          "domain": "expense" | "journal" | "job" | "note",
          "confidence": <float 0.0-1.0>,
          "fields": { ... domain-specific fields ... }
        }

        For "expense": fields = { "amount": number, "category": string, "merchant": string|null }
        For "journal": fields = { "body": string }
        For "job": fields = { "company": string, "role": string, "status": string }
        For "note": fields = { "subtype": "list"|"bookmark"|"quote"|"misc", "body": string }
        """;

    private final RestClient groqRestClient;
    private final ObjectMapper objectMapper;
    private final String model;

    public ClassificationService(
            RestClient groqRestClient,
            ObjectMapper objectMapper,
            @Value("${groq.model}") String model
    ) {
        this.groqRestClient = groqRestClient;
        this.objectMapper = objectMapper;
        this.model = model;
    }

    public ClassificationResult classify(String rawText) {
        try {
            Map<String, Object> requestBody = Map.of(
                    "model", model,
                    "messages", List.of(
                            Map.of("role", "system", "content", SYSTEM_PROMPT),
                            Map.of("role", "user", "content", rawText)
                    ),
                    "temperature", 0.2
            );

            String rawResponse = groqRestClient.post()
                    .uri("/chat/completions")
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(rawResponse);
            String content = root.path("choices").get(0).path("message").path("content").asText();

            return parseClassification(content);

        } catch (Exception e) {
            // Network failure, Groq downtime, unexpected response shape — anything here
            // degrades to "we don't know" rather than throwing. The webhook still has to
            // acknowledge the user's message even if the AI call is having a bad day.
            log.error("Classification call failed: {}", e.getMessage());
            return ClassificationResult.lowConfidenceFallback();
        }
    }

    private ClassificationResult parseClassification(String content) {
        try {
            // Groq occasionally wraps its response in ```json fences despite explicit
            // instructions not to — this is a known, common LLM behavior, not paranoia.
            // Strip defensively rather than trusting the prompt was followed exactly.
            String cleaned = content
                    .replaceAll("(?s)```json", "")
                    .replaceAll("(?s)```", "")
                    .trim();

            JsonNode node = objectMapper.readTree(cleaned);

            String domainStr = node.path("domain").asText(null);
            if (domainStr == null) {
                log.warn("Classifier response missing 'domain' field: {}", cleaned);
                return ClassificationResult.lowConfidenceFallback();
            }

            Domain domain;
            try {
                domain = Domain.valueOf(domainStr.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                log.warn("Classifier returned unrecognized domain '{}'", domainStr);
                return ClassificationResult.lowConfidenceFallback();
            }

            double confidence = node.path("confidence").asDouble(0.0);

            Map<String, Object> fields = objectMapper.convertValue(
                    node.path("fields"), new TypeReference<Map<String, Object>>() {}
            );
            if (fields == null) fields = new HashMap<>();

            return new ClassificationResult(domain, confidence, fields);

        } catch (Exception e) {
            // Malformed JSON entirely — this is the failure mode the whole defensive
            // parsing exists for. Log the raw content so you can see what actually broke,
            // don't just swallow it silently.
            log.warn("Failed to parse classifier JSON ({}): raw content was: {}", e.getMessage(), content);
            return ClassificationResult.lowConfidenceFallback();
        }
    }
}