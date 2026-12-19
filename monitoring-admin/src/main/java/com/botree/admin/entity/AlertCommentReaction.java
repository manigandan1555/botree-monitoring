package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

/** One emoji from one user on one comment. Composite PK = (comment, user, emoji). */
@Entity @Table(name = "bt_alert_comment_reaction")
@IdClass(AlertCommentReaction.PK.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertCommentReaction {
    @Id @Column(name = "comment_id") private Long commentId;
    @Id @Column(name = "user_id")    private Long userId;
    @Id @Column(length = 32)         private String emoji;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PK implements Serializable {
        private Long commentId;
        private Long userId;
        private String emoji;
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PK p)) return false;
            return Objects.equals(commentId, p.commentId)
                && Objects.equals(userId,    p.userId)
                && Objects.equals(emoji,     p.emoji);
        }
        @Override public int hashCode() { return Objects.hash(commentId, userId, emoji); }
    }
}
