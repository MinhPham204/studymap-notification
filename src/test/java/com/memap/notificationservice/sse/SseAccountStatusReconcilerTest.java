package com.memap.notificationservice.sse;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.MediaType.APPLICATION_JSON;

class SseAccountStatusReconcilerTest {
  @Test
  void closesSessionsForInactiveUserWhenPubSubEventWasMissed() {
    SseConnectionManager manager = new SseConnectionManager();
    manager.register("removed-user", "stream-1", new SseEmitter());

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server.expect(requestTo("http://profile.test/profile/internal/users/removed-user/status"))
        .andExpect(method(GET))
        .andExpect(header("X-Internal-Api-Key", "test-internal-key"))
        .andRespond(withSuccess("{\"result\":\"REMOVED\"}", APPLICATION_JSON));
    SseAccountStatusReconciler reconciler = new SseAccountStatusReconciler(manager, builder);
    ReflectionTestUtils.setField(reconciler, "profileServiceUrl", "http://profile.test/profile");
    ReflectionTestUtils.setField(reconciler, "internalApiKey", "test-internal-key");
    reconciler.reconcile();

    server.verify();
    assertEquals(java.util.Set.of(), manager.activeUserIds());
  }
}
