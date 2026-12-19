package com.botree.agent.channel;

import com.botree.agent.configsync.AgentContext;
import com.botree.agent.model.AlertEvent;

public interface NotificationChannel {
    /** TEAMS | EMAIL | FCM | WHATSAPP */
    String name();
    /** Sends the alert using channel-specific config. Return recipient-identifier for audit. */
    String send(AlertEvent event, AgentContext.ChannelConfig config) throws Exception;
}
