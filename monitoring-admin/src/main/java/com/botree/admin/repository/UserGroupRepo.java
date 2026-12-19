package com.botree.admin.repository;

import com.botree.admin.entity.UserGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UserGroupRepo extends JpaRepository<UserGroup, Long> {
    List<UserGroup> findByClientId(Long clientId);
    List<UserGroup> findByProjectId(Long projectId);
}
