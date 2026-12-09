
package com.secure.messenger.dto;

import java.util.List;

public record MessageHistoryResponse(
        List<MessageHistoryItemResponse> messages,
        String nextCursor,
        boolean hasMore
) {
}
