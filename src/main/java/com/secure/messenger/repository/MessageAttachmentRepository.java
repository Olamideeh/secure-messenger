
package com.secure.messenger.repository;

import com.secure.messenger.entity.MessageAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MessageAttachmentRepository
        extends JpaRepository<MessageAttachment, UUID> {

    List<MessageAttachment> findAllByMessage_Id(UUID messageId);
}
