package com.botree.admin.repository;

import com.botree.admin.entity.FcmDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FcmDeviceRepo extends JpaRepository<FcmDevice, Long> {
    List<FcmDevice> findByUserIdAndActiveTrue(Long userId);
    java.util.Optional<FcmDevice> findByUserIdAndDeviceToken(Long userId, String deviceToken);
}
