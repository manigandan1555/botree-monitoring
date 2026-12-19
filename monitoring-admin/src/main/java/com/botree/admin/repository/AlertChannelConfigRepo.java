package com.botree.admin.repository;

import com.botree.admin.entity.AlertChannelConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AlertChannelConfigRepo extends JpaRepository<AlertChannelConfig, Long> {
    List<AlertChannelConfig> findByClientId(Long clientId);
}
