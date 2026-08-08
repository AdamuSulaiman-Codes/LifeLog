package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.dto.EmailMessage;
import jakarta.mail.BodyPart;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.UIDFolder;
import jakarta.mail.search.AndTerm;
import jakarta.mail.search.ComparisonTerm;
import jakarta.mail.search.FlagTerm;
import jakarta.mail.search.ReceivedDateTerm;
import jakarta.mail.search.SearchTerm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;

@Service
public class MailClientService {

    private static final Logger log = LoggerFactory.getLogger(MailClientService.class);

    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final int windowDays;

    public MailClientService(
            @Value("${mail.imap.host}") String host,
            @Value("${mail.imap.port}") int port,
            @Value("${mail.imap.username}") String username,
            @Value("${mail.imap.password}") String password,
            @Value("${mail.scan.window-days}") int windowDays
    ) {
        this.host = host;
        this.port = port;
        this.username = username;
        this.password = password;
        this.windowDays = windowDays;
    }

    // Stage 1 of the scan: fetches ONLY subject + sender for unseen messages in
    // the window. No body content is pulled — a non-job email is never "opened"
    // by the bot. The caller decides from the subject whether to fetchBody() it.
    public List<EmailMessage> fetchRecentUnseen() {
        try (Store store = openStore()) {
            Folder inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_ONLY);
            try {
                Date cutoff = Date.from(
                        LocalDate.now().minusDays(windowDays).atStartOfDay(ZoneId.systemDefault()).toInstant());

                SearchTerm unseen = new FlagTerm(new Flags(Flags.Flag.SEEN), false);
                SearchTerm recent = new ReceivedDateTerm(ComparisonTerm.GE, cutoff);
                SearchTerm combined = new AndTerm(unseen, recent);

                Message[] messages = inbox.search(combined);
                List<EmailMessage> result = new ArrayList<>();
                UIDFolder uidFolder = (UIDFolder) inbox;

                for (Message message : messages) {
                    try {
                        result.add(new EmailMessage(
                                uidFolder.getUID(message),
                                safeAddress(message),
                                safeString(message.getSubject()),
                                ""
                        ));
                    } catch (Exception e) {
                        log.warn("Skipping unreadable email: {}", e.getMessage());
                    }
                }
                log.info("Mail scan: {} unseen email(s) in the last {} days", result.size(), windowDays);
                return result;
            } finally {
                inbox.close(false);
            }
        } catch (Exception e) {
            log.error("IMAP fetch failed: {}", e.getMessage());
            return List.of();
        }
    }

    // Stage 2: pull the body text for a single email the caller has already
    // decided is job-related (from its subject). Reconnects to avoid holding a
    // long-lived IMAP session open between polls.
    public String fetchBody(long uid) {
        try (Store store = openStore()) {
            Folder inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_ONLY);
            try {
                Message message = ((UIDFolder) inbox).getMessageByUID(uid);
                return message != null ? extractText(message) : "";
            } finally {
                inbox.close(false);
            }
        } catch (Exception e) {
            log.error("Failed to fetch body for uid {}: {}", uid, e.getMessage());
            return "";
        }
    }

    // Marks the given UIDs as read so the next poll skips them. Best-effort —
    // a failure here only means the email gets re-scanned next time.
    public void markSeen(List<Long> uids) {
        if (uids == null || uids.isEmpty()) return;
        try (Store store = openStore()) {
            Folder inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_WRITE);
            try {
                UIDFolder uidFolder = (UIDFolder) inbox;
                for (Long uid : uids) {
                    Message message = uidFolder.getMessageByUID(uid);
                    if (message != null) message.setFlag(Flags.Flag.SEEN, true);
                }
                log.info("Marked {} email(s) as read", uids.size());
            } finally {
                inbox.close(true);
            }
        } catch (Exception e) {
            log.error("Failed to mark emails as read: {}", e.getMessage());
        }
    }

    private Store openStore() throws Exception {
        Properties props = new Properties();
        props.put("mail.store.protocol", "imaps");
        props.put("mail.imaps.host", host);
        props.put("mail.imaps.port", String.valueOf(port));
        props.put("mail.imaps.ssl.enable", "true");
        props.put("mail.imaps.connectiontimeout", "15000");
        props.put("mail.imaps.timeout", "20000");

        Session session = Session.getInstance(props);
        Store store = session.getStore("imaps");
        store.connect(host, port, username, password);
        return store;
    }

    private String safeAddress(Message message) {
        try {
            jakarta.mail.Address[] from = message.getFrom();
            return from != null && from.length > 0 ? from[0].toString() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private String safeString(String value) {
        return value != null ? value : "";
    }

    // Pulls the readable text out of a message, handling multipart/HTML. HTML is
    // crudely stripped to text so the classifier sees the words, not the markup.
    private String extractText(Part part) {
        try {
            if (part.isMimeType("text/plain")) {
                return safeString((String) part.getContent());
            }
            if (part.isMimeType("text/html")) {
                return stripHtml(safeString((String) part.getContent()));
            }
            if (part.isMimeType("multipart/*")) {
                Multipart multipart = (Multipart) part.getContent();
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < multipart.getCount(); i++) {
                    BodyPart bodyPart = multipart.getBodyPart(i);
                    if (bodyPart.isMimeType("text/plain")) {
                        sb.append(safeString((String) bodyPart.getContent()));
                    } else if (bodyPart.isMimeType("multipart/*") || bodyPart.isMimeType("text/html")) {
                        sb.append(extractText(bodyPart));
                    }
                    if (sb.length() >= 3000) break;
                }
                return sb.toString();
            }
            return "";
        } catch (Exception e) {
            return "";
        }
    }

    private String stripHtml(String html) {
        return html.replaceAll("(?s)<style.*?</style>", " ")
                .replaceAll("(?s)<script.*?</script>", " ")
                .replaceAll("<[^>]+>", " ")
                .replaceAll("&nbsp;", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
