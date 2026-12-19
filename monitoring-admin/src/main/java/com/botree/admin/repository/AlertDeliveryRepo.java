package com.botree.admin.repository;

import com.botree.admin.entity.AlertDelivery;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AlertDeliveryRepo extends JpaRepository<AlertDelivery, Long> {
    List<AlertDelivery> findByAlertEventId(Long alertEventId);
    List<AlertDelivery> findByAlertEventIdAndEscalationLevel(Long alertEventId, Integer level);
    List<AlertDelivery> findByAlertEventIdAndChannelAndRecipient(Long alertEventId, String channel, String recipient);
}
