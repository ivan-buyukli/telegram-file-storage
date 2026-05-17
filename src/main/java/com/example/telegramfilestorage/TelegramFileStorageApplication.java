package com.example.telegramfilestorage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class TelegramFileStorageApplication {
    static void main(String[] args) {
        SpringApplication.run(TelegramFileStorageApplication.class, args);
    }
}
