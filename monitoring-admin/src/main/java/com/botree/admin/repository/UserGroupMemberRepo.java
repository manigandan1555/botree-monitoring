package com.botree.admin.repository;

import com.botree.admin.entity.UserGroupMember;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UserGroupMemberRepo extends JpaRepository<UserGroupMember, UserGroupMember.PK> {
    List<UserGroupMember> findByGroupId(Long groupId);
    List<UserGroupMember> findByUserId(Long userId);
}
