package com.skillbridge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.Type;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.converter.CompositeMessageConverter;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Talks to the real server over real WebSocket connections. */
class ChatWebSocketTest extends IntegrationTest {
    @LocalServerPort int port;

    private final ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    private final List<StompSession> open = new ArrayList<>();
    private Account ann;
    private Account bob;
    private Account eve;

    @BeforeEach
    void people() throws Exception {
        scheduler.initialize();
        ann = register("ann");
        bob = register("bob");
        eve = register("eve");
    }

    @AfterEach
    void disconnect() {
        for (StompSession session : open) {
            try {
                session.disconnect();
            } catch (IllegalStateException | MessageDeliveryException e) {
                // The server closes refused connections itself, possibly at this very moment.
            }
        }
        scheduler.shutdown();
    }

    @Test
    void handshakeWithoutAValidJwtIs401() {
        assertThatThrownBy(() -> handshake(new WebSocketHttpHeaders())).hasStackTraceContaining("[401]");

        WebSocketHttpHeaders badHeader = new WebSocketHttpHeaders();
        badHeader.setBearerAuth("not.a.jwt");
        assertThatThrownBy(() -> handshake(badHeader)).hasStackTraceContaining("[401]");

        WebSocketHttpHeaders badProtocol = new WebSocketHttpHeaders();
        badProtocol.setSecWebSocketProtocol(List.of("v12.stomp", "bearer.not.a.jwt"));
        assertThatThrownBy(() -> handshake(badProtocol)).hasStackTraceContaining("[401]");
    }

    @Test
    void browserStyleSubprotocolTokenIsAcceptedAndNotEchoed() throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setSecWebSocketProtocol(List.of("v12.stomp", "bearer." + ann.token()));
        WebSocketSession socket = handshake(headers);
        assertThat(socket.getAcceptedProtocol()).isEqualTo("v12.stomp");
        socket.close();
    }

    @Test
    void messagesReachBothPeersAndArePersistedInOrder() throws Exception {
        long id = confirmedSession(ann, bob);
        Client a = connect(ann);
        Client b = connect(bob);
        a.subscribe(room(id));
        b.subscribe(room(id));

        for (int i = 1; i <= 5; i++) {
            a.send(id, "message " + i);
        }
        List<String> live = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            JsonNode received = b.next();
            assertThat(received.get("senderId").asLong()).isEqualTo(ann.id());
            live.add(received.get("body").asText());
        }
        assertThat(live).containsExactly("message 1", "message 2", "message 3", "message 4", "message 5");
        assertThat(a.next().get("body").asText()).isEqualTo("message 1");

        b.send(id, "reply 👋");
        JsonNode reply = b.next();
        JsonNode history = read(getAs(bob, "/api/sessions/" + id + "/messages").andExpect(status().isOk()));
        assertThat(history.findValuesAsText("body")).containsExactly(
                "message 1", "message 2", "message 3", "message 4", "message 5", "reply 👋");
        assertThat(history.findValuesAsText("sentAt")).isSorted();
        assertThat(history.get(5)).isEqualTo(reply);

        JsonNode older = read(getAs(bob, "/api/sessions/" + id + "/messages?limit=2&before=" + history.get(3).get("id")));
        assertThat(older.findValuesAsText("body")).containsExactly("message 2", "message 3");
    }

    @Test
    void outsiderCannotSubscribeReadOrSend() throws Exception {
        long id = confirmedSession(ann, bob);
        Client intruder = connect(eve);
        intruder.subscribeOnly(room(id));
        assertThat(intruder.stompError()).isEqualTo("FORBIDDEN");

        Client sender = connect(eve);
        sender.subscribe("/user/queue/errors");
        sender.send(id, "let me in");
        assertThat(sender.next().get("code").asText()).isEqualTo("FORBIDDEN");

        getAs(eve, "/api/sessions/" + id + "/messages").andExpect(status().isForbidden());
        assertThat(messageCount()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/**", "/topic/sessions/*/chat", "/queue/errors", "/user/1/queue/errors"})
    void onlyKnownDestinationsCanBeSubscribed(String destination) throws Exception {
        Client client = connect(eve);
        client.subscribeOnly(destination);
        assertThat(client.stompError()).isEqualTo("FORBIDDEN");
    }

    @Test
    void publishingStraightToTheBrokerTopicIsRefused() throws Exception {
        long id = confirmedSession(ann, bob);
        Client victim = connect(bob);
        victim.subscribe(room(id));
        Client attacker = connect(eve);
        attacker.session.send(room(id), Map.of("body", "spoofed"));
        assertThat(attacker.stompError()).isEqualTo("FORBIDDEN");
        assertThat(victim.received.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void chatIsLockedUntilConfirmedAndAfterCancellation() throws Exception {
        long id = book(ann, bob, skill(bob, "TEACH", "Python"), tomorrow());
        Client early = connect(ann);
        early.subscribeOnly(room(id));
        assertThat(early.stompError()).isEqualTo("CHAT_LOCKED");
        getAs(ann, "/api/sessions/" + id + "/messages")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CHAT_LOCKED"));

        act(bob, id, "accept").andExpect(status().isOk());
        Client client = connect(ann);
        client.subscribe("/user/queue/errors");
        act(bob, id, "cancel").andExpect(status().isOk());
        client.send(id, "still there?");
        assertThat(client.next().get("code").asText()).isEqualTo("CHAT_LOCKED");
    }

    @Test
    void blankLongAndRapidMessagesAreRejectedWithoutDisconnecting() throws Exception {
        long id = confirmedSession(ann, bob);
        Client client = connect(ann);
        client.subscribe("/user/queue/errors");
        client.send(id, "   ");
        assertThat(client.next().get("code").asText()).isEqualTo("EMPTY_MESSAGE");
        client.send(id, "x".repeat(1001));
        assertThat(client.next().get("code").asText()).isEqualTo("MESSAGE_TOO_LONG");

        for (int i = 0; i < 20; i++) {
            client.send(id, "spam " + i);
        }
        assertThat(client.next().get("code").asText()).isEqualTo("RATE_LIMITED");
        assertThat(client.session.isConnected()).isTrue();
        assertThat(messageCount()).isBetween(10, 19);
    }

    private int messageCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM chat_messages", Integer.class);
    }

    private static String room(long id) {
        return "/topic/sessions/" + id + "/chat";
    }

    private URI endpoint() {
        return URI.create("ws://localhost:" + port + "/ws");
    }

    private WebSocketSession handshake(WebSocketHttpHeaders headers) throws Exception {
        return new StandardWebSocketClient().execute(new TextWebSocketHandler(), headers, endpoint())
                .get(10, TimeUnit.SECONDS);
    }

    private Client connect(Account who) throws Exception {
        WebSocketStompClient stomp = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(json);
        // ERROR frames are plain text, everything else is JSON.
        stomp.setMessageConverter(new CompositeMessageConverter(List.of(new StringMessageConverter(), converter)));
        stomp.setTaskScheduler(scheduler);
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setBearerAuth(who.token());
        Client client = new Client();
        client.session = stomp.connectAsync(endpoint(), headers, null, client).get(10, TimeUnit.SECONDS);
        client.session.setAutoReceipt(true);
        open.add(client.session);
        return client;
    }

    private static class Client extends StompSessionHandlerAdapter {
        final BlockingQueue<JsonNode> received = new LinkedBlockingQueue<>();
        final BlockingQueue<String> errors = new LinkedBlockingQueue<>();
        StompSession session;

        void subscribeOnly(String destination) {
            session.subscribe(destination, new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return JsonNode.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    received.add((JsonNode) payload);
                }
            });
        }

        void subscribe(String destination) throws Exception {
            subscribeOnly(destination);
            Thread.sleep(200);
        }

        void send(long sessionId, String body) {
            session.send("/app/sessions/" + sessionId + "/chat", Map.of("body", body));
        }

        JsonNode next() throws InterruptedException {
            JsonNode message = received.poll(5, TimeUnit.SECONDS);
            assertThat(message).as("message within 5 seconds").isNotNull();
            return message;
        }

        String stompError() throws InterruptedException {
            String error = errors.poll(5, TimeUnit.SECONDS);
            assertThat(error).as("STOMP ERROR within 5 seconds").isNotNull();
            return error;
        }

        /** Without a matching subscription, ERROR frames arrive here. */
        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            errors.add(String.valueOf(headers.getFirst("message")));
        }

        @Override
        public void handleException(StompSession s, StompCommand c, StompHeaders h, byte[] p, Throwable ex) {
            errors.add("client exception: " + ex);
        }
    }
}
