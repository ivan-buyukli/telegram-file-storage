package com.example.telegramfilestorage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Component
public class TelegramPollingJob {

    private static final Logger log = LoggerFactory.getLogger(TelegramPollingJob.class);

    private final TelegramClient telegramClient;
    private final FileRepository repository;

    private Long lastProcessedUpdateId;

    public TelegramPollingJob(
            TelegramClient telegramClient,
            FileRepository repository
    ) {
        this.telegramClient = telegramClient;
        this.repository = repository;
    }

    @Scheduled(fixedDelay = 3000)
    public void pollMessages() {
        try {
            Long offset = lastProcessedUpdateId == null ? null : lastProcessedUpdateId + 1;
            Map<String, Object> response = telegramClient.getUpdates(offset);
            if (response == null) return;
            Boolean ok = (Boolean) response.get("ok");
            if (ok == null || !ok) return;

            List<Map<String, Object>> updates = (List<Map<String, Object>>) response.get("result");
            if (updates == null || updates.isEmpty()) return;

            for (Map<String, Object> update : updates) {
                Long updateId = ((Number) update.get("update_id")).longValue();
                lastProcessedUpdateId = updateId;

                Map<String, Object> message = (Map<String, Object>) update.get("message");
                if (message == null) message = (Map<String, Object>) update.get("edited_message");
                if (message == null) message = (Map<String, Object>) update.get("channel_post");
                if (message == null) message = (Map<String, Object>) update.get("edited_channel_post");

                if (message == null) {
                    continue;
                }

                processMessage(message);
            }
        } catch (Throwable t) {
            log.error("Error while polling Telegram updates", t);
        }
    }

    @SuppressWarnings("unchecked")
    private void processMessage(Map<String, Object> message) {
        Object chatObj = message.get("chat");
        Long chatId = null;
        if (chatObj instanceof Map) {
            Object chatIdObj = ((Map<String, Object>) chatObj).get("id");
            if (chatIdObj instanceof Number) chatId = ((Number) chatIdObj).longValue();
        }
        Object messageIdObj = message.get("message_id");
        Long messageId = messageIdObj instanceof Number ? ((Number) messageIdObj).longValue() : null;
        Instant sentOn = null;
        Object dateObj = message.get("date");
        if (dateObj instanceof Number) {
            sentOn = Instant.ofEpochSecond(((Number) dateObj).longValue());
        }

        if (message.containsKey("document")) {
            Map<String, Object> doc = (Map<String, Object>) message.get("document");
            handleFileMap("document", doc, chatId, messageId, sentOn);
        } else if (message.containsKey("photo")) {
            List<Map<String, Object>> photos = (List<Map<String, Object>>) message.get("photo");
            if (photos != null && !photos.isEmpty()) {
                Map<String, Object> largest = photos.get(photos.size() - 1);
                handleFileMap("photo", largest, chatId, messageId, sentOn);
            }
        } else if (message.containsKey("audio")) {
            handleFileMap("audio", (Map<String, Object>) message.get("audio"), chatId, messageId, sentOn);
        } else if (message.containsKey("video")) {
            handleFileMap("video", (Map<String, Object>) message.get("video"), chatId, messageId, sentOn);
        } else if (message.containsKey("voice")) {
            handleFileMap("voice", (Map<String, Object>) message.get("voice"), chatId, messageId, sentOn);
        } else if (message.containsKey("sticker")) {
            handleFileMap("sticker", (Map<String, Object>) message.get("sticker"), chatId, messageId, sentOn);
        } else if (message.containsKey("animation")) {
            handleFileMap("animation", (Map<String, Object>) message.get("animation"), chatId, messageId, sentOn);
        } else {
            try {
                if (chatId != null && messageId != null) {
                    var existing = repository.findByChatIdAndMessageId(chatId, messageId);
                    if (existing.isPresent()) {
                        File toDelete = existing.get();
                        repository.deleteByFileId(toDelete.getFileId());
                        log.info("Deleted stored file because message content removed: chatId={}, messageId={}, fileId={}", chatId, messageId, toDelete.getFileId());
                        try {
                            telegramClient.sendMessage(chatId, "File metadata removed from storage (message deleted).");
                        } catch (Exception ignore) {
                            log.debug("Failed to send deletion confirmation to chat {}", chatId);
                        }
                        return;
                    }
                }
            } catch (Exception e) {
                log.warn("Error while checking/deleting stored file for chatId={}, messageId={}: {}", chatId, messageId, e.getMessage());
            }

            log.debug("Received message without supported file type (no stored file): chatId={}, messageId={}, content={}", chatId, messageId, message);
        }
    }

    @SuppressWarnings("unchecked")
    private void handleFileMap(String type,
                               Map<String, Object> fileMap,
                               Long chatId,
                               Long messageId,
                               Instant sentOn) {
        if (fileMap == null) return;
        Object fileIdObj = fileMap.get("file_id");
        Object fileUniqueIdObj = fileMap.get("file_unique_id");
        if (!(fileIdObj instanceof String)) return;

        String fileId = (String) fileIdObj;
        String fileUniqueId = fileUniqueIdObj instanceof String ? (String) fileUniqueIdObj : null;
        String fileName = fileMap.get("file_name") instanceof String ? (String) fileMap.get("file_name") : null;
        Long fileSize = fileMap.get("file_size") instanceof Number ? ((Number) fileMap.get("file_size")).longValue() : null;

        File entity = new File();
        entity.setFileId(fileId);
        entity.setFileUniqueId(fileUniqueId);
        entity.setFileType(type);
        entity.setFileName(fileName);
        entity.setFileSize(fileSize);
        entity.setChatId(chatId);
        entity.setMessageId(messageId);
        entity.setSentOn(sentOn != null ? sentOn : Instant.now());

        try {
            File stored = repository.saveIfNotExists(entity);
            String pretty = toPrettyJson(stored != null ? stored : entity);
            String html = "<pre>" + escapeHtml(pretty) + "</pre>";
            sendInChunksHtml(chatId, html);
        } catch (Exception e) {
            log.error("Failed to save file metadata or send confirmation", e);
        }
    }

    private String toPrettyJson(File entity) {
        return """
                {
                    "fileId": "%s",
                    "fileUniqueId": "%s",
                    "fileType": "%s",
                    "fileName": "%s",
                    "fileSize": %d,
                    "chatId": %d,
                    "messageId": %d,
                    "sentOn": "%s"
                }
                """.formatted(entity.getFileId(), entity.getFileUniqueId(), entity.getFileType(), entity.getFileName(), entity.getFileSize(), entity.getChatId(), entity.getMessageId(), entity.getSentOn());
    }

    private void sendInChunksHtml(Long chatId, String html) {
        if (chatId == null || html == null) return;
        final int MAX = 4000;
        int len = html.length();
        if (len <= MAX) {
            telegramClient.sendMessage(chatId, html, "HTML");
            return;
        }

        int start = 0;
        while (start < len) {
            int end = Math.min(len, start + MAX);
            String chunk = html.substring(start, end);
            try {
                telegramClient.sendMessage(chatId, chunk, "HTML");
            } catch (Exception e) {
                log.warn("Failed to send HTML chunk to chat {}: {}", chatId, e.getMessage());
            }
            start = end;
        }
    }

    private String escapeHtml(String s) {
        if (s == null) return null;
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
