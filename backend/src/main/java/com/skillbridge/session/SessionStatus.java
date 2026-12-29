package com.skillbridge.session;

import java.util.Set;

public enum SessionStatus {
    PENDING, CONFIRMED, COMPLETED, DECLINED, CANCELLED;

    /** Statuses that hold a slot in both participants' calendars. */
    public static final Set<SessionStatus> HOLDS_SLOT = Set.of(PENDING, CONFIRMED);

    public boolean chatOpen() {
        return this == CONFIRMED || this == COMPLETED;
    }
}
