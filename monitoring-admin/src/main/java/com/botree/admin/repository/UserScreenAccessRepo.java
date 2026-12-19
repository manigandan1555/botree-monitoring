package com.botree.admin.repository;

import com.botree.admin.entity.UserScreenAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UserScreenAccessRepo extends JpaRepository<UserScreenAccess, UserScreenAccess.PK> {
    List<UserScreenAccess> findByUserId(Long userId);
}
