package com.skillbridge.session;

import com.skillbridge.common.ApiException;
import com.skillbridge.skill.Skill;
import com.skillbridge.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A booked exchange. All lifecycle rules live here; each transition checks who may do it and when. */
@Entity
@Table(name = "exchange_sessions")
public class ExchangeSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User requester;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User partner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requester_teaches_id")
    private Skill requesterTeaches;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "partner_teaches_id")
    private Skill partnerTeaches;

    @Column(nullable = false)
    private Instant startAt;

    @Column(nullable = false)
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private SessionStatus status;

    @Column(nullable = false)
    private String note;

    @Column(nullable = false)
    private Instant createdAt;

    @Version
    private long version;

    protected ExchangeSession() {}

    public ExchangeSession(User requester, User partner, Skill requesterTeaches, Skill partnerTeaches,
                           Instant startAt, Instant endAt, SessionStatus status, String note) {
        this.requester = requester;
        this.partner = partner;
        this.requesterTeaches = requesterTeaches;
        this.partnerTeaches = partnerTeaches;
        this.startAt = startAt;
        this.endAt = endAt;
        this.status = status;
        this.note = note;
        this.createdAt = Instant.now();
    }

    public void accept(long actor, Instant now) {
        requirePartner(actor, "accept");
        requireStatus(SessionStatus.PENDING, "accepted");
        if (!startAt.isAfter(now)) {
            throw ApiException.conflict("SESSION_EXPIRED", "This request's start time has already passed.");
        }
        status = SessionStatus.CONFIRMED;
    }

    public void decline(long actor) {
        requirePartner(actor, "decline");
        requireStatus(SessionStatus.PENDING, "declined");
        status = SessionStatus.DECLINED;
    }

    /** The requester may withdraw a pending request; either participant may cancel a confirmed session. */
    public void cancel(long actor) {
        requireParticipant(actor);
        if (status == SessionStatus.PENDING && !isRequester(actor)) {
            throw ApiException.forbidden("Only the requester can withdraw a pending request. Decline it instead.");
        }
        if (status != SessionStatus.PENDING) {
            requireStatus(SessionStatus.CONFIRMED, "cancelled");
        }
        status = SessionStatus.CANCELLED;
    }

    public void complete(long actor, Instant now) {
        requireParticipant(actor);
        requireStatus(SessionStatus.CONFIRMED, "completed");
        if (startAt.isAfter(now)) {
            throw ApiException.conflict("SESSION_NOT_STARTED", "A session can be completed only after it has started.");
        }
        status = SessionStatus.COMPLETED;
    }

    public void requireParticipant(long userId) {
        if (!isRequester(userId) && partner.getId() != userId) {
            throw ApiException.forbidden("You are not a participant in this session.");
        }
    }

    public boolean isRequester(long userId) {
        return requester.getId() == userId;
    }

    public User peerOf(long userId) {
        return isRequester(userId) ? partner : requester;
    }

    private void requirePartner(long actor, String verb) {
        requireParticipant(actor);
        if (isRequester(actor)) {
            throw ApiException.forbidden("Only the invited peer can " + verb + " this request.");
        }
    }

    private void requireStatus(SessionStatus expected, String verb) {
        if (status != expected) {
            throw ApiException.conflict("INVALID_TRANSITION",
                    "A " + status.name().toLowerCase() + " session cannot be " + verb + ".");
        }
    }

    public Long getId() {
        return id;
    }

    public User getRequester() {
        return requester;
    }

    public User getPartner() {
        return partner;
    }

    public Skill getRequesterTeaches() {
        return requesterTeaches;
    }

    public Skill getPartnerTeaches() {
        return partnerTeaches;
    }

    public Instant getStartAt() {
        return startAt;
    }

    public Instant getEndAt() {
        return endAt;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }
}
