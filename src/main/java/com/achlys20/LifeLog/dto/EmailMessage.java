package com.achlys20.LifeLog.dto;

// A lightweight, decoupled view of a fetched email — just what the classifier
// and matcher need. The IMAP Message object itself never leaves MailClientService,
// so callers don't depend on jakarta.mail types.
public record EmailMessage(
        long uid,
        String from,
        String subject,
        String body
) {}
