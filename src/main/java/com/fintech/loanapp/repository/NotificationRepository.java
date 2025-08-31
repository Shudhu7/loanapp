package com.fintech.loanapp.repository;

import com.fintech.loanapp.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {
    
    Page<Notification> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
    
    Page<Notification> findByUserIdAndIsReadOrderByCreatedAtDesc(Long userId, Boolean isRead, Pageable pageable);
    
    List<Notification> findByChannelAndSentAtIsNull(Notification.NotificationChannel channel);
    
    @Query("SELECT COUNT(n) FROM Notification n WHERE n.user.id = :userId AND n.isRead = false")
    long countUnreadByUserId(@Param("userId") Long userId);
    
    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true WHERE n.user.id = :userId AND n.id IN :ids")
    void markAsReadByIds(@Param("userId") Long userId, @Param("ids") List<Long> ids);
    
    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true WHERE n.user.id = :userId")
    void markAllAsReadByUserId(@Param("userId") Long userId);
    
    @Query("SELECT n FROM Notification n WHERE n.sentAt IS NULL AND n.createdAt < :cutoff")
    List<Notification> findUnsentNotificationsOlderThan(@Param("cutoff") LocalDateTime cutoff);
    
    @Modifying
    @Query("UPDATE Notification n SET n.sentAt = :sentAt WHERE n.id = :id")
    void markAsSent(@Param("id") Long id, @Param("sentAt") LocalDateTime sentAt);
    
    @Query("SELECT COUNT(n) FROM Notification n WHERE n.type = :type AND n.sentAt IS NOT NULL")
    long countSentByType(@Param("type") Notification.NotificationType type);
}