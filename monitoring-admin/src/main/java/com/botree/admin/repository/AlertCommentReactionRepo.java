package com.botree.admin.repository;

import com.botree.admin.entity.AlertCommentReaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertCommentReactionRepo
        extends JpaRepository<AlertCommentReaction, AlertCommentReaction.PK> {

    List<AlertCommentReaction> findByCommentIdIn(List<Long> commentIds);
}
