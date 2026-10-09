package com.manacommunity.api.repository;

import com.manacommunity.common.enums.*;
import com.manacommunity.api.model.*;
import com.manacommunity.api.model.PostComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface PostCommentRepository extends JpaRepository<PostComment, Long> {
    List<PostComment> findByPostIdOrderByCreatedAtAsc(Long postId);
    List<PostComment> findByPostIdAndDeletedFalseOrderByCreatedAtAsc(Long postId);
    Page<PostComment> findByPostIdOrderByCreatedAtAsc(Long postId, Pageable pageable);
    long countByPostIdAndDeletedFalse(Long postId);

    @Query("SELECT c FROM PostComment c WHERE c.post.id = :postId AND c.parent IS NULL AND c.deleted = false ORDER BY c.pinned DESC, c.createdAt ASC")
    List<PostComment> findRootCommentsByPostId(@Param("postId") Long postId);

    @Query("SELECT c FROM PostComment c WHERE c.post.id = :postId AND c.deleted = false ORDER BY c.createdAt ASC")
    List<PostComment> findAllByPostId(@Param("postId") Long postId);
}


