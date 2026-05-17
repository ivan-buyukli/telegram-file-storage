package com.example.telegramfilestorage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;

@Component
public class TelegramClient {

    private final WebClient webClient;

    public TelegramClient(@Value("${telegram.bot-token}") String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("telegram.bot-token must be set");
        }
        this.webClient = WebClient.builder()
                .baseUrl("https://api.telegram.org/bot" + token)
                .build();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getUpdates(Long offset) {
        String uri = offset == null
                ? "/getUpdates?timeout=20"
                : "/getUpdates?timeout=20&offset=" + offset;
        return webClient.get()
                .uri(uri)
                .retrieve()
                .bodyToMono(Map.class)
                .block();
    }

    public void sendMessage(Long chatId, String text) {
        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", text
        );
        webClient.post()
                .uri("/sendMessage")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Void.class)
                .block();
    }

    public void sendMessage(Long chatId, String text, String parseMode) {
        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", text,
                "parse_mode", parseMode
        );
        webClient.post()
                .uri("/sendMessage")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Void.class)
                .block();
    }
}
