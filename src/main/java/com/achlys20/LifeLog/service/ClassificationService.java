package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.dto.ClassificationResult;
import com.achlys20.LifeLog.dto.EmailClassificationResult;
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

    // v4 — Expense removed entirely (deprecated, no longer offered). "list"
    // subtype removed from notes (scrapped in favor of doubling down on
    // bookmark/link detection). Added "practice" domain for the spaced-repetition
    // problem tracker (Blind 75-style curricula).
    private static final String SYSTEM_PROMPT = """
        You are a message classifier for a personal logging system with exactly four
        domains. Read the user's raw message and decide which ONE domain it belongs to.

        DOMAIN DEFINITIONS — these are narrower than they sound, read carefully:

        - "journal": genuine personal reflection — an emotional reaction, a feeling,
          or narrating something that happened WITH personal commentary attached.
          Test: would this sentence make sense written in a diary? Bare facts/plans
          with no reflection are NOT journal — those are note.

        - "job": ONLY tracking a job APPLICATION or interview process — company,
          role, and status.

        - "note": reminders, bookmarks, quotes, random facts, unclear/incomplete/
          gibberish text, or bare statements of fact with no personal reflection.
          This is the safe default domain. IMPORTANT: if the text contains a URL,
          or phrases like "check this out", "read later", "bookmark this",
          classify domain=note AND subtype=bookmark specifically.

        - "practice": the user solved, reviewed, or is talking about a coding/
          interview practice problem (e.g. LeetCode-style questions — "solved two
          sum", "did the reverse linked list problem again", "finally got binary
          search tree traversal"). Extract the problem name as cleanly as you can.

        CONFIDENCE CALIBRATION:
        - Gibberish, a single ambiguous word, or genuine uncertainty → confidence BELOW 0.5.
        - Only go above 0.8 when the domain is unambiguous given the definitions above.

        EXAMPLES:
        Input: "Applied to Flutterwave for a backend role"
        Output: {"domain":"job","confidence":0.9,"fields":{"company":"Flutterwave","role":"backend","status":"applied"}}

        Input: "Finally got the classifier working after fighting it all evening, feels really good"
        Output: {"domain":"journal","confidence":0.9,"fields":{"body":"Finally got the classifier working after fighting it all evening, feels really good"}}

        Input: "Meeting with the team is at 3pm tomorrow"
        Output: {"domain":"note","confidence":0.75,"fields":{"subtype":"misc","body":"Meeting with the team is at 3pm tomorrow"}}

        Input: "Check out this article on Postgres tsvector search https://example.com/article"
        Output: {"domain":"note","confidence":0.9,"fields":{"subtype":"bookmark","body":"Check out this article on Postgres tsvector search https://example.com/article"}}

        Input: "Solved two sum today, took a while but got it"
        Output: {"domain":"practice","confidence":0.9,"fields":{"problemName":"Two Sum"}}

        Input: "Reviewed reverse linked list again, still kind of shaky on it"
        Output: {"domain":"practice","confidence":0.85,"fields":{"problemName":"Reverse Linked List"}}

        Input: "hjkhiuekw"
        Output: {"domain":"note","confidence":0.15,"fields":{"subtype":"misc","body":"hjkhiuekw"}}

        Return ONLY valid JSON, no markdown code fences, no explanation, matching this shape:
        {
          "domain": "journal" | "job" | "note" | "practice",
          "confidence": <float 0.0-1.0>,
          "fields": { ... domain-specific fields ... }
        }

        For "journal": fields = { "body": string }
        For "job": fields = { "company": string, "role": string, "status": string }
        For "note": fields = { "subtype": "bookmark"|"quote"|"misc", "body": string }
        For "practice": fields = { "problemName": string }
        """;

    private final RestClient groqRestClient;
    private final ObjectMapper objectMapper;
    private final String model;

    // v1 — job-application email classifier. Deliberately separate from the
    // domain prompt: an email has a sender/subject/body, not a free-form log
    // message, and the only thing we want out of it is whether it moves one of
    // the user's job applications forward.
    private static final String EMAIL_SYSTEM_PROMPT = """
        You are a job-application email classifier. Given an email (from, subject,
        and body), decide whether it relates to a job application the user made,
        and if so, what it implies about that application.

        DECISION RULES:
        - jobRelated=false for: newsletters, spam, promotions, personal mail, bank
          notifications, receipts, social media, anything not about a specific job
          application.
        - "company": the hiring company / organization. Omit generic ATS senders
          (greenhouse, lever, workday, smartrecruiters) — use the actual company.
        - "role": the job title if mentioned, else null.
        - "status" — pick ONE of:
          - "applied": acknowledgement your application was received, or a "we're
            still reviewing your application" update.
          - "interview": an interview invitation, scheduling request, or follow-up
            about an interview.
          - "offer": a job offer or a strong positive step toward one (e.g. "we'd
            like to move forward").
          - "rejected": a rejection, "unfortunately...", "not moving forward", or
            "we'll keep your resume on file" after a rejection.
          - null: job-related but no actionable status (generic recruiter intro,
            "thanks for your interest", talent-pool email).
        - A single "we'll keep your resume on file" email is still a rejection.
        - If the email clearly references an ongoing process (interview/offer)
          the user already has, say so — don't downgrade it.

        Return ONLY valid JSON, no markdown, no explanation:
        { "jobRelated": true|false, "company": string|null, "role": string|null,
          "status": "applied"|"interview"|"offer"|"rejected"|null,
          "confidence": <float 0.0-1.0> }
        confidence = how sure you are that jobRelated is correct.
        """;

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
            return callClassifier(SYSTEM_PROMPT, rawText, this::parseClassification);
        } catch (Exception e) {
            log.error("Classification call failed: {}", e.getMessage());
            return ClassificationResult.lowConfidenceFallback();
        }
    }

    public EmailClassificationResult classifyEmail(String from, String subject, String body) {
        String input = "From: " + from + "\nSubject: " + subject + "\n\n" + body;
        try {
            return callClassifier(EMAIL_SYSTEM_PROMPT, input, this::parseEmailClassification);
        } catch (Exception e) {
            log.error("Email classification call failed: {}", e.getMessage());
            return EmailClassificationResult.notJobRelated();
        }
    }

    private <T> T callClassifier(String systemPrompt, String userContent, java.util.function.Function<String, T> parser) throws Exception {
        Map<String, Object> requestBody = Map.of(
                "model", model,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userContent)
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

        return parser.apply(content);
    }

    private EmailClassificationResult parseEmailClassification(String content) {
        try {
            String cleaned = content
                    .replaceAll("(?s)```json", "")
                    .replaceAll("(?s)```", "")
                    .trim();

            JsonNode node = objectMapper.readTree(cleaned);

            boolean jobRelated = node.path("jobRelated").asBoolean(false);
            if (!jobRelated) return EmailClassificationResult.notJobRelated();

            String company = node.path("company").asText(null);
            String role = node.path("role").asText(null);
            String status = node.path("status").asText(null);
            double confidence = node.path("confidence").asDouble(0.0);

            return new EmailClassificationResult(true, company, role, status, confidence);

        } catch (Exception e) {
            log.warn("Failed to parse email classifier JSON ({}): raw content was: {}", e.getMessage(), content);
            return EmailClassificationResult.notJobRelated();
        }
    }

    private ClassificationResult parseClassification(String content) {        try {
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

            // Expense is deprecated and never offered in the prompt anymore — if
            // the model somehow still returns it (hallucination), reject rather
            // than silently letting a scrapped domain back in through the side door.
            if (domain == Domain.EXPENSE) {
                log.warn("Classifier returned deprecated EXPENSE domain, rejecting");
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