package com.example.telegramfilestorage;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface FileRepository extends JpaRepository<File, String> {

    Optional<File> findByFileUniqueId(String fileUniqueId);

    Optional<File> findByChatIdAndMessageId(Long chatId, Long messageId);

    void deleteByFileId(String fileId);

    /**
     * Save the entity only if it does not already exist (by file_unique_id or file_id).
     * If an existing record is found it is returned unchanged.
     */
    @Transactional
    default File saveIfNotExists(File file) {
        if (file == null) return null;

        String uniqueId = file.getFileUniqueId();
        if (uniqueId != null) {
            Optional<File> byUnique = findByFileUniqueId(uniqueId);
            if (byUnique.isPresent()) return byUnique.get();
        }

        String fileId = file.getFileId();
        if (fileId != null && existsById(fileId)) {
            return findById(fileId).orElse(file);
        }

        return save(file);
    }
}
