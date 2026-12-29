package com.skillbridge.session;

import com.skillbridge.skill.Skill;
import com.skillbridge.user.User;
import java.time.Instant;

/** A session as seen by one participant: "you" and "peer" instead of requester and partner. */
public record SessionView(long id, SessionStatus status, Instant startAt, Instant endAt, String note,
                          boolean requestedByYou, Peer peer, String youTeach, String youLearn, Integer yourRating) {

    public record Peer(long id, String displayName, String timezone, Double averageRating, int ratingCount) {}

    static SessionView of(ExchangeSession s, long me, Integer yourRating) {
        User peer = s.peerOf(me);
        boolean requester = s.isRequester(me);
        return new SessionView(s.getId(), s.getStatus(), s.getStartAt(), s.getEndAt(), s.getNote(), requester,
                new Peer(peer.getId(), peer.getDisplayName(), peer.getTimezone(),
                        peer.getAverageRating(), peer.getRatingCount()),
                name(requester ? s.getRequesterTeaches() : s.getPartnerTeaches()),
                name(requester ? s.getPartnerTeaches() : s.getRequesterTeaches()),
                yourRating);
    }

    private static String name(Skill skill) {
        return skill == null ? null : skill.getName();
    }
}
