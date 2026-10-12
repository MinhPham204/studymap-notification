package com.memap.notificationservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = "app.mongodb.initialize-on-startup=false")
class NotificationServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
