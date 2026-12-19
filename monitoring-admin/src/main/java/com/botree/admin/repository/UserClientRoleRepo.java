package com.botree.admin.repository;

import com.botree.admin.entity.UserClientRole;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UserClientRoleRepo extends JpaRepository<UserClientRole, UserClientRole.PK> {
    List<UserClientRole> findByUserId(Long userId);
    List<UserClientRole> findByUserIdAndClientId(Long userId, Long clientId);
}
