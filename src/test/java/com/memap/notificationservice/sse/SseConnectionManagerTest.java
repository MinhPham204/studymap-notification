package com.memap.notificationservice.sse;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.mockito.Mockito.*;

class SseConnectionManagerTest {
  @Test
  void disabledAccountClosesOnlyThatUsersConnectionsAndIsIdempotent() {
    SseConnectionManager manager = new SseConnectionManager();
    SseEmitter first = mock(SseEmitter.class);
    SseEmitter second = mock(SseEmitter.class);
    SseEmitter otherUser = mock(SseEmitter.class);
    manager.register("disabled-user", "one", first);
    manager.register("disabled-user", "two", second);
    manager.register("active-user", "three", otherUser);

    manager.closeAll("disabled-user");
    manager.closeAll("disabled-user");

    verify(first, times(1)).complete();
    verify(second, times(1)).complete();
    verifyNoInteractions(otherUser);
  }
}
