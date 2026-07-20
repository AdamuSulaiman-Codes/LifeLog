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

    // v3 — sharpened the journal-vs-note boundary (the AI was defaulting
    // reflective/emotional text to "note" too often) and made bookmark
    // detection explicit (URLs and "check this out" phrasing were landing
    // in misc instead of the bookmark subtype).
    private static final String SYSTEM_PROMPT = """
        You are a message classifier for a personal logging system with exactly four
        domains. Read the user's raw message and decide which ONE domain it belongs to.

        DOMAIN DEFINITIONS — these are narrower than they sound, read carefully:

        - "expense": ALL money movement, both spent and received. Money OUT (paid,
          bought, spent) is a positive amount. Money IN (got paid, received, income)
          is a NEGATIVE amount with category "Income".

        - "journal": genuine personal reflection — an emotional reaction, a feeling,
          or narrating something that happened WITH personal commentary attached.
          Test: would this sentence make sense written in a diary? "Felt really good
          about finally fixing the classifier" is journal. "Meeting is at 3pm
          tomorrow" is NOT journal even though it's personal — it's a bare fact with
          no reflection, so it's note. When in doubt: does the text express how the
          person FEELS about something, or just state WHAT happened/will happen?
          Feelings → journal. Bare facts/plans → note.

        - "job": ONLY tracking a job APPLICATION or interview process — company,
          role, and status. Never use this for money received from a job.

        - "note": everything else — reminders, lists, bookmarks, quotes, random
          facts, unclear/incomplete/gibberish text, or bare statements of fact
          with no personal reflection attached. This is the safe default domain.
          IMPORTANT: if the text contains a URL, or phrases like "check this out",
          "read later", "bookmark this", "article about", classify it as
          domain=note AND subtype=bookmark specifically — do not default these to misc.

        CONFIDENCE CALIBRATION:
        - Gibberish, a single ambiguous word, or genuine uncertainty → confidence BELOW 0.5.
        - Only go above 0.8 when the domain is unambiguous given the definitions above.

        EXAMPLES:
        Input: "Paid 18000 for fuel today"
        Output: {"domain":"expense","confidence":0.95,"fields":{"amount":18000,"category":"Transport","merchant":null}}

        Input: "Got 300 from a job today"
        Output: {"domain":"expense","confidence":0.85,"fields":{"amount":-300,"category":"Income","merchant":null}}

        Input: "Applied to Flutterwave for a backend role"
        Output: {"domain":"job","confidence":0.9,"fields":{"company":"Flutterwave","role":"backend","status":"applied"}}

        Input: "Finally got the classifier working after fighting it all evening, feels really good"
        Output: {"domain":"journal","confidence":0.9,"fields":{"body":"Finally got the classifier working after fighting it all evening, feels really good"}}

        Input: "Meeting with the team is at 3pm tomorrow"
        Output: {"domain":"note","confidence":0.75,"fields":{"subtype":"misc","body":"Meeting with the team is at 3pm tomorrow"}}

        Input: "Feeling anxious about the interview tomorrow, hope it goes well"
        Output: {"domain":"journal","confidence":0.85,"fields":{"body":"Feeling anxious about the interview tomorrow, hope it goes well"}}

        Input: "Check out this article on Postgres tsvector search https://example.com/article"
        Output: {"domain":"note","confidence":0.9,"fields":{"subtype":"bookmark","body":"Check out this article on Postgres tsvector search https://example.com/article"}}

        Input: "hjkhiuekw"
        Output: {"domain":"note","confidence":0.15,"fields":{"subtype":"misc","body":"hjkhiuekw"}}

        Return ONLY valid JSON, no markdown code fences, no explanation, matching this shape:
        {
          "domain": "expense" | "journal" | "job" | "note",
          "confidence": <float 0.0-1.0>,
          "fields": { ... domain-specific fields ... }
        }

        For "expense": fields = { "amount": number (negative = income), "category": string, "merchant": string|null }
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
            log.error("Classification call failed: {}", e.getMessage());
            return ClassificationResult.lowConfidenceFallback();
        }
    }

    private ClassificationResult parseClassification(String content) {
        try {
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
            log.warn("Failed to parse classifier JSON ({}): raw content was: {}", e.getMessage(), content);
            return ClassificationResult.lowConfidenceFallback();
        }
    }
}