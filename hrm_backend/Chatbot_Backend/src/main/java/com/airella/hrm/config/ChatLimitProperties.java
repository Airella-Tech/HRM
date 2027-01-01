
package com.airella.hrm.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "chat.limits")
public class ChatLimitProperties {

    private int maxMessageLength = 2000;
    private int maxMessagesPerConversation = 50;
    private int sessionTimeoutMinutes = 30;

    public int getMaxMessageLength() {
        return maxMessageLength;
    }

    public void setMaxMessageLength(int maxMessageLength) {
        this.maxMessageLength = maxMessageLength;
    }

    public int getMaxMessagesPerConversation() {
        return maxMessagesPerConversation;
    }

    public void setMaxMessagesPerConversation(
            int maxMessagesPerConversation) {
        this.maxMessagesPerConversation =
                maxMessagesPerConversation;
    }

    public int getSessionTimeoutMinutes() {
        return sessionTimeoutMinutes;
    }

    public void setSessionTimeoutMinutes(
            int sessionTimeoutMinutes) {
        this.sessionTimeoutMinutes =
                sessionTimeoutMinutes;
    }
}
