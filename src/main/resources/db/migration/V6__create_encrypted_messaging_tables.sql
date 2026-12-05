
-- =========================================================
-- V6: ENCRYPTED MESSAGING TABLES
-- =========================================================


-- =========================================================
-- 1. MESSAGES
-- =========================================================

CREATE TABLE messages (
                          id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                          conversation_id UUID NOT NULL,
                          sender_device_id UUID NOT NULL,

                          idempotency_key UUID NOT NULL,
                          request_fingerprint BYTEA NOT NULL,

                          message_type VARCHAR(20) NOT NULL,

                          created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                          edited_at TIMESTAMPTZ,

                          edit_deadline TIMESTAMPTZ NOT NULL
                              DEFAULT (CURRENT_TIMESTAMP + INTERVAL '15 minutes'),

                          edit_version INTEGER NOT NULL DEFAULT 1,

                          deleted_for_everyone_at TIMESTAMPTZ,
                          deleted_by_user_id UUID,

                          CONSTRAINT fk_messages_conversation
                              FOREIGN KEY (conversation_id)
                                  REFERENCES conversations(id),

                          CONSTRAINT fk_messages_sender_device
                              FOREIGN KEY (sender_device_id)
                                  REFERENCES devices(id),

                          CONSTRAINT fk_messages_deleted_by
                              FOREIGN KEY (deleted_by_user_id)
                                  REFERENCES users(id),

                          CONSTRAINT uq_messages_idempotency
                              UNIQUE (sender_device_id, idempotency_key),

                          CONSTRAINT chk_messages_fingerprint
                              CHECK (octet_length(request_fingerprint) = 32),

                          CONSTRAINT chk_messages_type
                              CHECK (message_type IN ('TEXT', 'IMAGE', 'VIDEO', 'AUDIO', 'FILE')),

                          CONSTRAINT chk_messages_edit_version
                              CHECK (edit_version >= 1),

                          CONSTRAINT chk_messages_edit_deadline
                              CHECK (edit_deadline >= created_at),

                          CONSTRAINT chk_messages_edited_at
                              CHECK (
                                  edited_at IS NULL
                                      OR (
                                      edited_at >= created_at
                                          AND edited_at <= edit_deadline
                                      )
                                  ),

                          CONSTRAINT chk_messages_deletion
                              CHECK (
                                  (deleted_for_everyone_at IS NULL AND deleted_by_user_id IS NULL)
                                      OR
                                  (deleted_for_everyone_at IS NOT NULL AND deleted_by_user_id IS NOT NULL)
                                  )
);


CREATE INDEX idx_messages_conversation_cursor
    ON messages (conversation_id, created_at DESC, id DESC);


-- =========================================================
-- 2. MESSAGE DELIVERIES
-- =========================================================

CREATE TABLE message_deliveries (
                                    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                    message_id UUID NOT NULL,
                                    recipient_device_id UUID NOT NULL,

                                    message_version INTEGER NOT NULL,

                                    delivery_purpose VARCHAR(20) NOT NULL,

                                    ciphertext BYTEA NOT NULL,

                                    encryption_protocol VARCHAR(50) NOT NULL,
                                    protocol_version VARCHAR(50) NOT NULL,

                                    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

                                    attempt_count INTEGER NOT NULL DEFAULT 0,
                                    next_attempt_at TIMESTAMPTZ,

                                    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                    delivered_at TIMESTAMPTZ,
                                    read_at TIMESTAMPTZ,

                                    CONSTRAINT fk_deliveries_message
                                        FOREIGN KEY (message_id)
                                            REFERENCES messages(id)
                                            ON DELETE CASCADE,

                                    CONSTRAINT fk_deliveries_device
                                        FOREIGN KEY (recipient_device_id)
                                            REFERENCES devices(id),

                                    CONSTRAINT uq_message_device_version
                                        UNIQUE (
                                                message_id,
                                                recipient_device_id,
                                                message_version,
                                                delivery_purpose
                                            ),

                                    CONSTRAINT chk_delivery_version
                                        CHECK (message_version >= 1),

                                    CONSTRAINT chk_delivery_purpose
                                        CHECK (delivery_purpose IN ('RECIPIENT', 'SENDER_SYNC')),

                                    CONSTRAINT chk_delivery_ciphertext
                                        CHECK (
                                            octet_length(ciphertext) > 0
                                                AND octet_length(ciphertext) <= 10485760
                                            ),

                                    CONSTRAINT chk_delivery_status
                                        CHECK (
                                            status IN (
                                                       'PENDING',
                                                       'DELIVERED',
                                                       'READ',
                                                       'FAILED',
                                                       'SUPERSEDED',
                                                       'CANCELLED'
                                                )
                                            ),

                                    CONSTRAINT chk_delivery_attempt_count
                                        CHECK (attempt_count >= 0),

                                    CONSTRAINT chk_delivery_timestamp_consistency
                                        CHECK (
                                            (
                                                status IN ('PENDING', 'FAILED', 'SUPERSEDED', 'CANCELLED')
                                                    AND delivered_at IS NULL
                                                    AND read_at IS NULL
                                                )
                                                OR
                                            (
                                                status = 'DELIVERED'
                                                    AND delivered_at IS NOT NULL
                                                    AND read_at IS NULL
                                                )
                                                OR
                                            (
                                                status = 'READ'
                                                    AND delivered_at IS NOT NULL
                                                    AND read_at IS NOT NULL
                                                    AND read_at >= delivered_at
                                                )
                                            ),

                                    CONSTRAINT chk_sender_sync_not_read
                                        CHECK (
                                            delivery_purpose = 'RECIPIENT'
                                                OR status <> 'READ'
                                            )
);


CREATE INDEX idx_deliveries_device_status
    ON message_deliveries (
                           recipient_device_id,
                           status,
                           next_attempt_at,
                           created_at
        );


CREATE INDEX idx_deliveries_message_version
    ON message_deliveries (message_id, message_version);


-- =========================================================
-- 3. MESSAGE ATTACHMENTS
-- =========================================================

CREATE TABLE message_attachments (
                                     id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                     message_id UUID NOT NULL,

                                     storage_key TEXT NOT NULL UNIQUE,
                                     storage_upload_id TEXT,

                                     encrypted_size_bytes BIGINT NOT NULL,
                                     ciphertext_hash BYTEA NOT NULL,

                                     upload_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

                                     created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                     completed_at TIMESTAMPTZ,

                                     storage_delete_status VARCHAR(20) NOT NULL DEFAULT 'NOT_REQUESTED',
                                     storage_delete_requested_at TIMESTAMPTZ,
                                     storage_deleted_at TIMESTAMPTZ,
                                     storage_delete_attempt_count INTEGER NOT NULL DEFAULT 0,
                                     next_storage_delete_attempt_at TIMESTAMPTZ,

                                     CONSTRAINT fk_attachments_message
                                         FOREIGN KEY (message_id)
                                             REFERENCES messages(id)
                                             ON DELETE RESTRICT,

                                     CONSTRAINT chk_attachment_size
                                         CHECK (encrypted_size_bytes > 0),

                                     CONSTRAINT chk_attachment_hash
                                         CHECK (octet_length(ciphertext_hash) = 32),

                                     CONSTRAINT chk_attachment_upload_status
                                         CHECK (
                                             upload_status IN (
                                                               'PENDING',
                                                               'UPLOADING',
                                                               'COMPLETED',
                                                               'FAILED',
                                                               'CANCELLED'
                                                 )
                                             ),

                                     CONSTRAINT chk_attachment_completion
                                         CHECK (
                                             (upload_status = 'COMPLETED' AND completed_at IS NOT NULL)
                                                 OR
                                             (upload_status <> 'COMPLETED' AND completed_at IS NULL)
                                             ),

                                     CONSTRAINT chk_attachment_delete_status
                                         CHECK (
                                             storage_delete_status IN (
                                                                       'NOT_REQUESTED',
                                                                       'PENDING',
                                                                       'DELETED'
                                                 )
                                             ),

                                     CONSTRAINT chk_attachment_delete_timestamp
                                         CHECK (
                                             (
                                                 storage_delete_status = 'NOT_REQUESTED'
                                                     AND storage_delete_requested_at IS NULL
                                                     AND storage_deleted_at IS NULL
                                                 )
                                                 OR
                                             (
                                                 storage_delete_status = 'PENDING'
                                                     AND storage_delete_requested_at IS NOT NULL
                                                     AND storage_deleted_at IS NULL
                                                 )
                                                 OR
                                             (
                                                 storage_delete_status = 'DELETED'
                                                     AND storage_delete_requested_at IS NOT NULL
                                                     AND storage_deleted_at IS NOT NULL
                                                 )
                                             ),

                                     CONSTRAINT chk_attachment_delete_attempts
                                         CHECK (storage_delete_attempt_count >= 0)
);


CREATE INDEX idx_attachments_message
    ON message_attachments (message_id);


CREATE INDEX idx_attachments_pending_deletion
    ON message_attachments (
                            storage_delete_status,
                            next_storage_delete_attempt_at
        )
    WHERE storage_delete_status = 'PENDING';


-- =========================================================
-- 4. MESSAGE USER DELETIONS
-- =========================================================

CREATE TABLE message_user_deletions (
                                        id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                        message_id UUID NOT NULL,
                                        user_id UUID NOT NULL,

                                        deleted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                        CONSTRAINT fk_user_deletions_message
                                            FOREIGN KEY (message_id)
                                                REFERENCES messages(id)
                                                ON DELETE CASCADE,

                                        CONSTRAINT fk_user_deletions_user
                                            FOREIGN KEY (user_id)
                                                REFERENCES users(id)
                                                ON DELETE CASCADE,

                                        CONSTRAINT uq_message_user_deletion
                                            UNIQUE (message_id, user_id)
);


CREATE INDEX idx_user_deletions_user
    ON message_user_deletions (user_id, deleted_at);
